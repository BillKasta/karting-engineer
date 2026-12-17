package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LivePitKartDto;
import com.kartingengineer.app.dto.LivePitLaneDto;
import com.kartingengineer.app.dto.LivePitStateDto;

import com.kartingengineer.app.model.LiveKartStint;
import com.kartingengineer.app.model.LiveLap;
import com.kartingengineer.app.model.LivePitStop;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class LiveKartStatisticsService {

    private final LiveLapHistoryService lapHistoryService;

    private final LivePitService pitService;

    public LiveKartStatisticsService(
            LiveLapHistoryService lapHistoryService,
            LivePitService pitService) {

        this.lapHistoryService = lapHistoryService;
        this.pitService = pitService;
    }

    public List<LiveKartStint> getKartStintHistory(
            int kartNumber) {

        List<LivePitStop> pitStops =
                pitService.getPitStopHistory();

        List<LiveLap> laps =
                lapHistoryService.getAllLaps();

        return calculateKartHistory(
                kartNumber,
                pitStops,
                laps
        );
    }

    public Optional<LiveKartStint> getLastStint(
            int kartNumber) {

        List<LiveKartStint> history =
                getKartStintHistory(kartNumber);

        return history.isEmpty()

                ? Optional.empty()

                : Optional.of(
                history.get(history.size() - 1)
        );
    }

    public LivePitStateDto getPitStateWithStatistics() {

        LivePitStateDto state =
                pitService.getPitState();

        if (!state.configured()) {

            return state;
        }

        List<LivePitStop> pitStops =
                pitService.getPitStopHistory();

        List<LiveLap> laps =
                lapHistoryService.getAllLaps();

        List<LivePitLaneDto> updatedLanes =
                new ArrayList<>();

        for (LivePitLaneDto lane :
                state.pitLanes()) {

            List<LivePitKartDto> updatedKarts =
                    new ArrayList<>();

            for (LivePitKartDto kart :
                    lane.karts()) {

                List<LiveKartStint> history =
                        calculateKartHistory(
                                kart.kartNumber(),
                                pitStops,
                                laps
                        );

                LiveKartStint lastStint =
                        history.isEmpty()

                                ? null

                                : history.get(
                                history.size() - 1
                        );

                if (lastStint == null

                        || lastStint.connectionGeneration()
                        != state.connectionGeneration()

                        || !Objects.equals(
                        lastStint.sessionId(),
                        state.sessionId()
                )) {

                    updatedKarts.add(
                            new LivePitKartDto(
                                    kart.kartNumber(),
                                    null,
                                    null,
                                    0
                            )
                    );

                } else {

                    updatedKarts.add(
                            new LivePitKartDto(
                                    kart.kartNumber(),
                                    lastStint.bestLapMillis(),
                                    lastStint.averageLapMillis(),
                                    lastStint.recordedLaps()
                            )
                    );
                }
            }

            updatedLanes.add(
                    new LivePitLaneDto(
                            lane.laneNumber(),
                            updatedKarts
                    )
            );
        }

        return new LivePitStateDto(
                state.configured(),
                state.dataAvailable(),
                state.connectionGeneration(),
                state.sessionId(),
                updatedLanes,
                state.activePitStops(),
                state.completedPitStops()
        );
    }

    // ==================================================
    // KART HISTORY
    // ==================================================

    private List<LiveKartStint> calculateKartHistory(
            int kartNumber,
            List<LivePitStop> pitStops,
            List<LiveLap> laps) {

        return pitStops.stream()

                .filter(stop ->
                        stop.incomingKartNumber()
                                == kartNumber
                )

                .sorted(
                        Comparator.comparingLong(
                                LivePitStop::pitStopId
                        )
                )

                .map(stop ->
                        calculateStint(
                                stop,
                                pitStops,
                                laps
                        )
                )

                .toList();
    }

    // ==================================================
    // STINT STATISTICS
    // ==================================================

    private LiveKartStint calculateStint(
            LivePitStop currentStop,
            List<LivePitStop> pitStops,
            List<LiveLap> laps) {

        LivePitStop previousStop = pitStops.stream()

                .filter(stop ->
                        stop.pitStopId()
                                < currentStop.pitStopId()
                )

                .filter(stop ->
                        sameContext(
                                stop,
                                currentStop
                        )
                )

                .filter(stop ->
                        stop.participantId()
                                .equals(
                                        currentStop.participantId()
                                )
                )

                .max(
                        Comparator.comparingLong(
                                LivePitStop::pitStopId
                        )
                )

                .orElse(null);

        List<LiveLap> validLaps;

        if (previousStop != null

                && (!previousStop.isCompleted()

                || previousStop.lapNumberAtEntry() == null

                || previousStop.outgoingKartNumber()
                != currentStop.incomingKartNumber())) {

            /*
             * The beginning of this stint is ambiguous.
             */

            validLaps = List.of();

        } else {

            validLaps = laps.stream()

                    .filter(lap ->
                            belongsToStint(
                                    lap,
                                    currentStop,
                                    previousStop
                            )
                    )

                    .filter(lap ->
                            !isPitLap(
                                    lap,
                                    pitStops
                            )
                    )

                    .sorted(
                            Comparator.comparingInt(
                                    LiveLap::lapNumber
                            )
                    )

                    .toList();
        }

        Long bestLapMillis = validLaps.stream()

                .mapToLong(LiveLap::lapTimeMillis)

                .min()

                .stream()

                .boxed()

                .findFirst()

                .orElse(null);

        Double averageLapMillis = validLaps.isEmpty()

                ? null

                : validLaps.stream()

                .mapToLong(
                        LiveLap::lapTimeMillis
                )

                .average()

                .orElseThrow();

        Integer firstRecordedLap =
                validLaps.isEmpty()

                        ? null

                        : validLaps.get(0)
                        .lapNumber();

        Integer lastRecordedLap =
                validLaps.isEmpty()

                        ? null

                        : validLaps.get(
                        validLaps.size() - 1
                ).lapNumber();

        return new LiveKartStint(
                currentStop.connectionGeneration(),
                currentStop.sessionId(),
                currentStop.pitStopId(),
                currentStop.participantId(),
                currentStop.teamName(),
                currentStop.incomingKartNumber(),
                validLaps.size(),
                bestLapMillis,
                averageLapMillis,
                firstRecordedLap,
                lastRecordedLap,
                currentStop.entryTimestamp()
        );
    }

    // ==================================================
    // LAP VALIDATION
    // ==================================================

    private boolean belongsToStint(
            LiveLap lap,
            LivePitStop currentStop,
            LivePitStop previousStop) {

        if (lap.connectionGeneration()
                != currentStop.connectionGeneration()) {

            return false;
        }

        if (!Objects.equals(
                lap.sessionId(),
                currentStop.sessionId())) {

            return false;
        }

        if (!lap.participantId().equals(
                currentStop.participantId())) {

            return false;
        }

        /*
         * Before the first manual pit stop,
         * only the provider's kart number is known.
         */

        if (previousStop == null

                && !Objects.equals(
                lap.kartNumber(),
                currentStop.incomingKartNumber()
        )) {

            return false;
        }

        /*
         * After a manual kart change, our pit history
         * determines the kart used during the stint.
         *
         * The provider's kart number may remain unchanged.
         */

        if (currentStop.lapNumberAtEntry() == null

                || lap.lapNumber()
                > currentStop.lapNumberAtEntry()) {

            return false;
        }

        if (lap.receivedAt().isAfter(
                currentStop.entryTimestamp())) {

            return false;
        }

        if (previousStop != null) {

            long previousPitLap =
                    (long) previousStop.lapNumberAtEntry()
                            + 1L;

            if (lap.lapNumber() <= previousPitLap) {

                return false;
            }

            if (previousStop.isRecovered()

                    && !lap.receivedAt().isAfter(
                    previousStop.completionTimestamp()
            )) {

                return false;
            }

            if (previousStop.isRecovered()

                    && lap.lastLapTimestamp() != null

                    && !lap.lastLapTimestamp().isAfter(
                    previousStop.completionTimestamp()
            )) {

                return false;
            }
        }

        return true;
    }

    private boolean isPitLap(
            LiveLap lap,
            List<LivePitStop> pitStops) {

        return pitStops.stream()

                .filter(stop ->
                        stop.connectionGeneration()
                                == lap.connectionGeneration()
                )

                .filter(stop ->
                        Objects.equals(
                                stop.sessionId(),
                                lap.sessionId()
                        )
                )

                .filter(stop ->
                        stop.participantId()
                                .equals(lap.participantId())
                )

                .filter(stop ->
                        stop.lapNumberAtEntry() != null
                )

                .anyMatch(stop ->
                        (long) stop.lapNumberAtEntry() + 1L
                                == lap.lapNumber()
                );
    }

    private boolean sameContext(
            LivePitStop first,
            LivePitStop second) {

        return first.connectionGeneration()
                == second.connectionGeneration()

                && Objects.equals(
                first.sessionId(),
                second.sessionId()
        );
    }
}