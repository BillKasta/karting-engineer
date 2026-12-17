package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.*;

@Service
public class LivePitService {

    private static final Logger log =
            LoggerFactory.getLogger(LivePitService.class);

    private final LiveRaceConfigurationService configurationService;
    private final LiveConnectionService liveConnectionService;

    private final List<Deque<Integer>> pitLanes =
            new ArrayList<>();

    private final List<LivePitStop> pitStopHistory =
            new ArrayList<>();

    private final Map<String, LivePitStop> activePitStops =
            new LinkedHashMap<>();

    private final Map<String, Integer> manualKartAssignments =
            new HashMap<>();

    private LiveRaceConfiguration initializedConfiguration;

    private long initializedGeneration = -1;

    private long nextPitStopId = 1;

    public LivePitService(
            LiveRaceConfigurationService configurationService,
            LiveConnectionService liveConnectionService) {

        this.configurationService = configurationService;
        this.liveConnectionService = liveConnectionService;
    }

    @Scheduled(fixedDelay = 200)
    public synchronized void updatePitStops() {

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        ensureInitialized(configuration);

        if (activePitStops.isEmpty()) {
            return;
        }

        LiveConnectionService.LiveConnectionState state =
                liveConnectionService.getConnectionState();

        if (!hasUsableData(state, configuration)) {
            return;
        }

        reconcilePitStops(state.snapshot());
    }

    // ==================================================
    // PIT STOP COMPLETION AND RECOVERY
    // ==================================================

    private void reconcilePitStops(
            LiveRaceSnapshot snapshot) {

        Iterator<Map.Entry<String, LivePitStop>> iterator =
                activePitStops.entrySet().iterator();

        while (iterator.hasNext()) {

            Map.Entry<String, LivePitStop> active =
                    iterator.next();

            LivePitStop stop = active.getValue();

            List<LiveTimingEntry> matchingParticipants =
                    snapshot.entries()
                            .stream()
                            .filter(entry ->
                                    Objects.equals(
                                            entry.participantId(),
                                            stop.participantId()
                                    )
                            )
                            .toList();

            // A missing or ambiguous participant cannot confirm a pit.

            if (matchingParticipants.size() != 1) {
                continue;
            }

            LiveTimingEntry participant =
                    matchingParticipants.get(0);

            LivePitStop completed;

            if (canComplete(stop, participant, snapshot)) {

                completed = stop.complete(
                        snapshot.receivedAt(),
                        participant.lastLapMillis()
                );

                log.info(
                        "Live pit completed: id={}, participant={}, pitLapMillis={}",
                        stop.pitStopId(),
                        stop.participantId(),
                        participant.lastLapMillis()
                );

            } else if (
                    LivePitRecoveryPolicy.canRecover(
                            stop,
                            snapshot
                    )
            ) {

                completed = stop.recover(
                        snapshot.receivedAt()
                );

                log.warn(
                        "Live pit recovered: id={}, participant={}, entryLap={}, currentLap={}, pitTime=unknown",
                        stop.pitStopId(),
                        stop.participantId(),
                        stop.lapNumberAtEntry(),
                        participant.totalLaps()
                );

            } else {

                continue;
            }

            replaceHistoryEntry(completed);

            iterator.remove();
        }
    }

    private boolean canComplete(
            LivePitStop stop,
            LiveTimingEntry participant,
            LiveRaceSnapshot snapshot) {

        if (participant == null || stop.isCompleted()) {
            return false;
        }

        if (snapshot.receivedAt() == null
                || stop.entryTimestamp() == null
                || !snapshot.receivedAt()
                .isAfter(stop.entryTimestamp())) {

            return false;
        }

        if (!Objects.equals(
                stop.sessionId(),
                snapshot.sessionId())) {

            return false;
        }

        if (snapshot.sessionStatus() == LiveSessionStatus.WAITING
                || snapshot.sessionStatus() == LiveSessionStatus.PAUSED) {

            return false;
        }

        if (stop.lapNumberAtEntry() == null
                || stop.lapNumberAtEntry() < 0
                || participant.totalLaps() == null) {

            return false;
        }

        long expectedLap =
                (long) stop.lapNumberAtEntry() + 1L;

        if (participant.totalLaps().longValue()
                != expectedLap) {

            return false;
        }

        if (participant.lastLapMillis() == null
                || participant.lastLapMillis() <= 0) {

            return false;
        }

        if (participant.lastLapTimestamp() != null
                && participant.lastLapTimestamp()
                .isBefore(stop.entryTimestamp())) {

            return false;
        }

        /*
         * Pit completion is based on the next recorded lap.
         *
         * The provider's kart number and inPit flag
         * are not required to confirm our manual pit stop.
         */

        return true;
    }

    private void replaceHistoryEntry(
            LivePitStop completed) {

        for (int i = 0; i < pitStopHistory.size(); i++) {

            if (pitStopHistory.get(i).pitStopId()
                    == completed.pitStopId()) {

                pitStopHistory.set(i, completed);

                return;
            }
        }

        throw new IllegalStateException(
                "Pit stop history entry not found"
        );
    }

    // ==================================================
    // MANUAL KART ASSIGNMENTS
    // ==================================================

    private Integer getEffectiveKartNumber(
            LiveTimingEntry participant) {

        Integer manualKart =
                manualKartAssignments.get(
                        participant.participantId()
                );

        if (manualKart != null) {
            return manualKart;
        }

        return participant.kartNumber();
    }

    private boolean isKartAssignedToOtherParticipant(
            int kartNumber,
            String excludedParticipantId,
            LiveRaceSnapshot snapshot) {

        for (Map.Entry<String, Integer> assignment :
                manualKartAssignments.entrySet()) {

            if (!assignment.getKey()
                    .equals(excludedParticipantId)

                    && Objects.equals(
                    assignment.getValue(),
                    kartNumber
            )) {

                return true;
            }
        }

        return snapshot.entries()
                .stream()
                .filter(entry ->
                        !entry.participantId()
                                .equals(excludedParticipantId)
                )
                .anyMatch(entry ->
                        Objects.equals(
                                getEffectiveKartNumber(entry),
                                kartNumber
                        )
                );
    }

    // ==================================================
    // PIT STATE
    // ==================================================

    public synchronized LivePitStateDto getPitState() {

        updatePitStops();

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        ensureInitialized(configuration);

        LiveConnectionService.LiveConnectionState state =
                liveConnectionService.getConnectionState();

        boolean dataAvailable =
                hasUsableData(state, configuration);

        List<LivePitLaneDto> lanes = new ArrayList<>();

        for (int i = 0; i < pitLanes.size(); i++) {

            List<LivePitKartDto> karts =
                    pitLanes.get(i)
                            .stream()
                            .map(kartNumber ->
                                    new LivePitKartDto(
                                            kartNumber,
                                            null,
                                            null,
                                            0
                                    )
                            )
                            .toList();

            lanes.add(
                    new LivePitLaneDto(i + 1, karts)
            );
        }

        int completedStops = (int) pitStopHistory
                .stream()
                .filter(LivePitStop::isCompleted)
                .count();

        return new LivePitStateDto(
                configuration.configured(),
                dataAvailable,
                configuration.connectionGeneration(),
                configuration.sessionId(),
                lanes,
                List.copyOf(activePitStops.values()),
                completedStops
        );
    }

    // ==================================================
    // PIT STOP DECLARATION
    // ==================================================

    public synchronized LivePitStop performPitStop(
            LivePitStopRequest request) {

        validateRequest(request);

        updatePitStops();

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        ensureInitialized(configuration);

        if (!configuration.configured()) {

            throw conflict(
                    "Configure the live race first"
            );
        }

        LiveConnectionService.LiveConnectionState state =
                liveConnectionService.getConnectionState();

        if (!hasUsablePitActionData(state, configuration)) {

            throw conflict(
                    "Reliable live timing data is unavailable"
            );
        }

        LiveRaceSnapshot snapshot = state.snapshot();

        validateRequestContext(request, state);

        if (snapshot.sessionStatus() == LiveSessionStatus.FINISHED
                || snapshot.sessionStatus() == LiveSessionStatus.WAITING
                || snapshot.sessionStatus() == LiveSessionStatus.PAUSED) {

            throw conflict(
                    "Pit stops are unavailable in the current session state"
            );
        }

        String participantId = request.participantId();

        if (activePitStops.containsKey(participantId)) {

            throw conflict(
                    "Participant already has an active pit stop"
            );
        }

        LiveTimingEntry participant =
                snapshot.entries()
                        .stream()
                        .filter(entry ->
                                entry.participantId()
                                        .equals(participantId)
                        )
                        .findFirst()
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Live participant not found"
                                )
                        );

        /*
         * The expected kart number still checks that
         * the frontend is using the current snapshot.
         */

        if (!Objects.equals(
                participant.kartNumber(),
                request.expectedKartNumber())) {

            throw conflict(
                    "Participant timing data has changed"
            );
        }

        /*
         * The actual pit queue uses our manually
         * tracked kart assignment after the first stop.
         */

        Integer incomingKart =
                getEffectiveKartNumber(participant);

        if (incomingKart == null || incomingKart <= 0) {

            throw conflict(
                    "Participant kart number is unknown or invalid"
            );
        }

        if (participant.totalLaps() == null
                || participant.totalLaps() < 0) {

            throw conflict(
                    "Participant lap count is unknown"
            );
        }

        if (!Objects.equals(
                participant.totalLaps(),
                request.expectedTotalLaps())) {

            throw conflict(
                    "Participant lap count has changed"
            );
        }

        if (isKartAssignedToOtherParticipant(
                incomingKart,
                participantId,
                snapshot)) {

            throw conflict(
                    "Incoming kart assignment is ambiguous"
            );
        }

        int laneNumber = request.laneNumber();

        if (laneNumber < 1
                || laneNumber > pitLanes.size()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid pit lane number"
            );
        }

        Deque<Integer> lane =
                pitLanes.get(laneNumber - 1);

        Integer outgoingKart = lane.peekFirst();

        if (outgoingKart == null) {

            throw conflict(
                    "Selected pit lane is empty"
            );
        }

        if (isKartInPit(incomingKart)) {

            throw conflict(
                    "Incoming kart is already recorded in the pits"
            );
        }

        if (Objects.equals(
                incomingKart,
                outgoingKart)) {

            throw conflict(
                    "Incoming and outgoing kart cannot be the same"
            );
        }

        if (isKartAssignedToOtherParticipant(
                outgoingKart,
                participantId,
                snapshot)) {

            throw conflict(
                    "Outgoing kart is still assigned to a participant"
            );
        }

        boolean outgoingKartReserved =
                activePitStops.values()
                        .stream()
                        .anyMatch(stop ->
                                stop.outgoingKartNumber()
                                        == outgoingKart
                        );

        if (outgoingKartReserved) {

            throw conflict(
                    "Outgoing kart is already reserved"
            );
        }

        LiveConnectionService.LiveConnectionState latestState =
                liveConnectionService.getConnectionState();

        if (latestState.connectionGeneration()
                != state.connectionGeneration()

                || latestState.snapshot() != snapshot

                || !hasUsablePitActionData(
                latestState,
                configuration
        )) {

            throw conflict(
                    "Live timing data changed. Retry the pit stop"
            );
        }

        Instant observedLapStart =
                liveConnectionService.getObservedLapStart(
                        state.connectionGeneration(),
                        snapshot,
                        participantId,
                        participant.totalLaps()
                );

        Instant declaredAt = Instant.now();

        LivePitStop pitStop = new LivePitStop(
                nextPitStopId++,
                state.connectionGeneration(),
                snapshot.sessionId(),
                participantId,
                participant.teamName(),
                laneNumber,
                incomingKart,
                outgoingKart,
                participant.totalLaps(),
                declaredAt,
                participant.lastLapTimestamp(),
                null,
                null,
                null,
                null,
                observedLapStart
        );

        lane.removeFirst();

        lane.addLast(incomingKart);

        manualKartAssignments.put(
                participantId,
                outgoingKart
        );

        activePitStops.put(
                participantId,
                pitStop
        );

        pitStopHistory.add(pitStop);

        log.info(
                "Live pit declared: participant={}, incomingKart={}, outgoingKart={}, entryLap={}",
                participantId,
                incomingKart,
                outgoingKart,
                participant.totalLaps()
        );

        return pitStop;
    }

    // ==================================================
    // PIT HISTORY
    // ==================================================

    public synchronized List<LivePitStop> getPitStopHistory() {

        updatePitStops();

        return List.copyOf(pitStopHistory);
    }

    public synchronized LivePitStop getActivePitStop(
            String participantId) {

        updatePitStops();

        return activePitStops.get(participantId);
    }

    public synchronized LivePitStop getLastCompletedPitStop(
            String participantId) {

        updatePitStops();

        for (int i = pitStopHistory.size() - 1; i >= 0; i--) {

            LivePitStop stop = pitStopHistory.get(i);

            if (stop.isCompleted()
                    && stop.participantId()
                    .equals(participantId)) {

                return stop;
            }
        }

        return null;
    }

    public synchronized boolean hasPitStopHistory() {

        updatePitStops();

        return !pitStopHistory.isEmpty();
    }

    // ==================================================
    // INITIALIZATION
    // ==================================================

    private void ensureInitialized(
            LiveRaceConfigurationDto configuration) {

        if (!configuration.configured()) {

            clearState();

            return;
        }

        if (initializedConfiguration
                == configuration.configuration()

                && initializedGeneration
                == configuration.connectionGeneration()) {

            return;
        }

        clearState();

        initializedConfiguration =
                configuration.configuration();

        initializedGeneration =
                configuration.connectionGeneration();

        for (List<Integer> initialLane :
                initializedConfiguration.initialPitKarts()) {

            pitLanes.add(
                    new ArrayDeque<>(initialLane)
            );
        }
    }

    // ==================================================
    // DATA FRESHNESS
    // ==================================================

    private boolean hasMatchingContext(
            LiveConnectionService.LiveConnectionState state,
            LiveRaceConfigurationDto configuration) {

        if (!configuration.configured()

                || state.snapshot() == null

                || state.connectionInfo().status()
                != ConnectionStatus.CONNECTED

                || state.connectionGeneration()
                != configuration.connectionGeneration()) {

            return false;
        }

        LiveRaceSnapshot snapshot = state.snapshot();

        if (snapshot.providerType()
                != configuration.providerType()) {

            return false;
        }

        if (!Objects.equals(
                snapshot.sessionId(),
                configuration.sessionId())

                || !Objects.equals(
                snapshot.sessionName(),
                configuration.sessionName())) {

            return false;
        }

        return !snapshot.entries().isEmpty();
    }

    private boolean hasUsableData(
            LiveConnectionService.LiveConnectionState state,
            LiveRaceConfigurationDto configuration) {

        if (!hasMatchingContext(state, configuration)) {

            return false;
        }

        return LiveDataAvailabilityPolicy.isAvailable(
                state.connectionInfo(),
                state.snapshot()
        );
    }

    private boolean hasUsablePitActionData(
            LiveConnectionService.LiveConnectionState state,
            LiveRaceConfigurationDto configuration) {

        if (!hasMatchingContext(state, configuration)) {

            return false;
        }

        return LiveDataAvailabilityPolicy.isAvailable(
                state.connectionInfo(),
                state.snapshot()
        );
    }

    // ==================================================
    // REQUEST VALIDATION
    // ==================================================

    private void validateRequest(
            LivePitStopRequest request) {

        if (request == null

                || request.connectionGeneration() == null

                || request.participantId() == null

                || request.participantId().isBlank()

                || request.laneNumber() == null

                || request.expectedKartNumber() == null

                || request.expectedTotalLaps() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Required pit stop information is missing"
            );
        }
    }

    private void validateRequestContext(
            LivePitStopRequest request,
            LiveConnectionService.LiveConnectionState state) {

        if (request.connectionGeneration()
                != state.connectionGeneration()) {

            throw conflict(
                    "Live timing connection has changed"
            );
        }

        if (!Objects.equals(
                request.sessionId(),
                state.snapshot().sessionId())

                || !Objects.equals(
                request.sessionName(),
                state.snapshot().sessionName())) {

            throw conflict(
                    "Live race session has changed"
            );
        }
    }

    private boolean isKartInPit(int kartNumber) {

        return pitLanes.stream()
                .anyMatch(lane ->
                        lane.contains(kartNumber)
                );
    }

    private void clearState() {

        pitLanes.clear();

        pitStopHistory.clear();

        activePitStops.clear();

        manualKartAssignments.clear();

        initializedConfiguration = null;

        initializedGeneration = -1;

        nextPitStopId = 1;
    }

    private ResponseStatusException conflict(
            String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }
}