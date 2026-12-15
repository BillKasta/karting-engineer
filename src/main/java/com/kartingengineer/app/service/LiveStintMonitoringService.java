package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class LiveStintMonitoringService {

    private final LiveMyTeamService myTeamService;

    private final LivePitService pitService;

    private final LiveRaceConfigurationService configurationService;

    private final LiveConnectionService connectionService;

    private ManualStart manualStart;

    public LiveStintMonitoringService(
            LiveMyTeamService myTeamService,
            LivePitService pitService,
            LiveRaceConfigurationService configurationService,
            LiveConnectionService connectionService) {

        this.myTeamService = myTeamService;

        this.pitService = pitService;

        this.configurationService = configurationService;

        this.connectionService = connectionService;
    }

    // ==================================================
    // MANUAL STINT START
    // ==================================================

    public synchronized LiveStintStatusDto setManualStart(
            LiveStintStartRequest request) {

        if (request == null
                || request.connectionGeneration() == null
                || request.participantId() == null
                || request.elapsedSeconds() == null
                || request.elapsedSeconds() < 0
                || request.elapsedSeconds() > 86400L) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid manual stint time"
            );
        }

        LiveMyTeamDto team = myTeamService.getMyTeam();

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        LiveConnectionService.LiveConnectionState state =
                connectionService.getConnectionState();

        if (!team.selected()
                || !team.available()
                || !configuration.configured()
                || !hasUsableData(
                state,
                team,
                configuration
        )) {

            throw conflict(
                    "Fresh live race data is required"
            );
        }

        LiveRaceSnapshot snapshot = state.snapshot();

        if (request.connectionGeneration()
                != state.connectionGeneration()

                || !Objects.equals(
                request.participantId(),
                team.participantId()
        )

                || !Objects.equals(
                request.sessionId(),
                snapshot.sessionId()
        )

                || !Objects.equals(
                request.sessionName(),
                snapshot.sessionName()
        )) {

            throw conflict(
                    "Live race or selected team has changed"
            );
        }

        if (snapshot.sessionStatus() == LiveSessionStatus.FINISHED
                || snapshot.sessionStatus() == LiveSessionStatus.PAUSED
                || snapshot.sessionStatus() == LiveSessionStatus.WAITING) {

            throw conflict(
                    "Manual stint start is unavailable in this session state"
            );
        }

        if (pitService.getActivePitStop(
                team.participantId()
        ) != null) {

            throw conflict(
                    "Cannot set stint time during an active pit stop"
            );
        }

        LivePitStop previousStop =
                pitService.getLastCompletedPitStop(
                        team.participantId()
                );

        manualStart = new ManualStart(

                team.connectionGeneration(),

                team.sessionId(),

                team.participantId(),

                configuration.configuration(),

                previousStop == null
                        ? null
                        : previousStop.pitStopId(),

                Instant.now().minusSeconds(
                        request.elapsedSeconds()
                ),

                UUID.randomUUID().toString()
        );

        return getMyTeamStint();
    }

    // ==================================================
    // STINT STATUS
    // ==================================================

    public synchronized LiveStintStatusDto getMyTeamStint() {

        LiveMyTeamDto team = myTeamService.getMyTeam();

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        if (!team.selected()
                || !configuration.configured()) {

            manualStart = null;

            return hidden();
        }

        if (team.connectionGeneration()
                != configuration.connectionGeneration()

                || !Objects.equals(
                team.sessionId(),
                configuration.sessionId()
        )) {

            manualStart = null;

            return hidden();
        }

        LiveRaceConfiguration rules =
                configuration.configuration();

        Long minimum = rules.minStintMinutes() == null

                ? null

                : rules.minStintMinutes() * 60000L;

        Long maximum = rules.maxStintMinutes() == null

                ? null

                : rules.maxStintMinutes() * 60000L;

        LiveConnectionService.LiveConnectionState state =
                connectionService.getConnectionState();

        if (!team.available()
                || !hasUsableData(
                state,
                team,
                configuration
        )) {

            return createStatus(

                    team,
                    false,
                    null,
                    null,
                    null,
                    minimum,
                    maximum,
                    LiveStintStatusDto.Status.DATA_UNAVAILABLE
            );
        }

        List<LivePitStop> completedStops =
                pitService.getPitStopHistory()
                        .stream()
                        .filter(LivePitStop::isCompleted)
                        .filter(stop ->
                                stop.connectionGeneration()
                                        == team.connectionGeneration()
                        )
                        .filter(stop ->
                                Objects.equals(
                                        stop.sessionId(),
                                        team.sessionId()
                                )
                        )
                        .filter(stop ->
                                stop.participantId()
                                        .equals(team.participantId())
                        )
                        .toList();

        LivePitStop previousStop =
                completedStops.isEmpty()

                        ? null

                        : completedStops.get(
                        completedStops.size() - 1
                );

        int stintNumber =
                completedStops.size() + 1;

        Long previousStopId = previousStop == null

                ? null

                : previousStop.pitStopId();

        validateManualStart(
                team,
                configuration,
                previousStopId
        );

        Instant stintStart = null;

        String stintKey = null;

        if (manualStart != null) {

            stintStart = manualStart.startedAt();

            stintKey = manualStart.key();

        } else if (previousStop != null) {

            stintKey = team.connectionGeneration()

                    + ":" + team.participantId()

                    + ":" + previousStop.pitStopId();

            // A recovered pit stop does not provide
            // a reliable actual stint start timestamp.

            if (previousStop.pitLapTimeMillis() != null
                    && previousStop.pitLapTimeMillis() > 0) {

                stintStart =
                        previousStop.completionTimestamp();
            }
        }

        LivePitStop activeStop =
                pitService.getActivePitStop(
                        team.participantId()
                );

        LiveSessionStatus raceStatus =
                state.snapshot().sessionStatus();

        if (raceStatus == LiveSessionStatus.FINISHED) {

            return createStatus(

                    team,
                    true,
                    stintNumber,
                    stintKey,
                    null,
                    minimum,
                    maximum,
                    LiveStintStatusDto.Status.FINISHED
            );
        }

        if (raceStatus == LiveSessionStatus.PAUSED
                || raceStatus == LiveSessionStatus.WAITING) {

            return createStatus(

                    team,
                    false,
                    stintNumber,
                    stintKey,
                    null,
                    minimum,
                    maximum,
                    LiveStintStatusDto.Status.PAUSED
            );
        }

        Long elapsed = null;

        if (stintStart != null) {

            Instant end = activeStop == null

                    ? Instant.now()

                    : activeStop.entryTimestamp();

            elapsed = Math.max(

                    0L,

                    Duration.between(
                            stintStart,
                            end
                    ).toMillis()
            );
        }

        LiveStintStatusDto.Status status;

        if (activeStop != null) {

            status = LiveStintStatusDto.Status.IN_PIT;

        } else if (elapsed == null) {

            status = LiveStintStatusDto.Status.UNKNOWN_START;

        } else {

            status = determineStatus(
                    elapsed,
                    minimum,
                    maximum
            );
        }

        return createStatus(

                team,
                true,
                stintNumber,
                stintKey,
                elapsed,
                minimum,
                maximum,
                status
        );
    }

    // ==================================================
    // STINT LIMITS
    // ==================================================

    private LiveStintStatusDto.Status determineStatus(
            long elapsed,
            Long minimum,
            Long maximum) {

        if (maximum != null) {

            if (elapsed > maximum) {

                return LiveStintStatusDto.Status.MAXIMUM_EXCEEDED;
            }

            if (elapsed == maximum) {

                return LiveStintStatusDto.Status.MAXIMUM_REACHED;
            }

            long remaining = maximum - elapsed;

            if (remaining <= 60000L) {

                return LiveStintStatusDto.Status.ONE_MINUTE_REMAINING;
            }

            if (remaining <= 120000L) {

                return LiveStintStatusDto.Status.TWO_MINUTES_REMAINING;
            }
        }

        if (minimum != null && elapsed < minimum) {

            return LiveStintStatusDto.Status.BELOW_MINIMUM;
        }

        return LiveStintStatusDto.Status.WITHIN_LIMITS;
    }

    private void validateManualStart(
            LiveMyTeamDto team,
            LiveRaceConfigurationDto configuration,
            Long previousStopId) {

        if (manualStart == null) {

            return;
        }

        if (manualStart.generation()
                != team.connectionGeneration()

                || !Objects.equals(
                manualStart.sessionId(),
                team.sessionId()
        )

                || !Objects.equals(
                manualStart.participantId(),
                team.participantId()
        )

                || manualStart.configuration()
                != configuration.configuration()

                || !Objects.equals(
                manualStart.previousStopId(),
                previousStopId
        )) {

            manualStart = null;
        }
    }

    // ==================================================
    // DATA FRESHNESS
    // ==================================================

    private boolean hasUsableData(
            LiveConnectionService.LiveConnectionState state,
            LiveMyTeamDto team,
            LiveRaceConfigurationDto configuration) {

        LiveRaceSnapshot snapshot = state.snapshot();

        if (snapshot == null

                || state.connectionInfo().status()
                != ConnectionStatus.CONNECTED

                || state.connectionGeneration()
                != team.connectionGeneration()

                || state.connectionGeneration()
                != configuration.connectionGeneration()

                || snapshot.providerType()
                != configuration.providerType()

                || !Objects.equals(
                snapshot.sessionId(),
                configuration.sessionId()
        )

                || !Objects.equals(
                snapshot.sessionName(),
                configuration.sessionName()
        )) {

            return false;
        }

        return LiveDataFreshnessPolicy.isFresh(
                snapshot.providerType(),
                snapshot.receivedAt()
        )

                && snapshot.entries()
                .stream()
                .anyMatch(entry ->
                        entry.participantId()
                                .equals(team.participantId())
                );
    }

    // ==================================================
    // DTO CREATION
    // ==================================================

    private LiveStintStatusDto createStatus(
            LiveMyTeamDto team,
            boolean available,
            Integer stintNumber,
            String stintKey,
            Long elapsed,
            Long minimum,
            Long maximum,
            LiveStintStatusDto.Status status) {

        return new LiveStintStatusDto(

                true,
                available,

                elapsed != null,

                team.connectionGeneration(),
                team.sessionId(),

                team.participantId(),
                team.teamName(),
                team.kartNumber(),

                stintNumber,
                stintKey,

                elapsed,
                minimum,
                maximum,

                elapsed == null || minimum == null

                        ? null

                        : Math.max(0L, minimum - elapsed),

                elapsed == null || maximum == null

                        ? null

                        : Math.max(0L, maximum - elapsed),

                elapsed == null || minimum == null

                        ? null

                        : elapsed >= minimum,

                elapsed == null || maximum == null

                        ? null

                        : elapsed >= maximum,

                status
        );
    }

    private LiveStintStatusDto hidden() {

        return new LiveStintStatusDto(

                false,
                false,
                false,

                -1L,
                null,

                null,
                null,
                null,

                null,
                null,

                null,
                null,
                null,

                null,
                null,

                null,
                null,

                LiveStintStatusDto.Status.HIDDEN
        );
    }

    private ResponseStatusException conflict(
            String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }

    private record ManualStart(

            long generation,

            String sessionId,

            String participantId,

            LiveRaceConfiguration configuration,

            Long previousStopId,

            Instant startedAt,

            String key

    ) {
    }
}