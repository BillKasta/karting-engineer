package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveMyTeamDto;
import com.kartingengineer.app.dto.LivePitStateDto;
import com.kartingengineer.app.dto.LivePitTimerDto;
import com.kartingengineer.app.dto.LiveRaceConfigurationDto;

import com.kartingengineer.app.model.LivePitStop;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

@Service
public class LivePitTimerService {

    private static final long COMPLETED_DISPLAY_SECONDS = 60L;

    private final LiveMyTeamService myTeamService;

    private final LivePitService pitService;

    private final LiveRaceConfigurationService configurationService;

    public LivePitTimerService(
            LiveMyTeamService myTeamService,
            LivePitService pitService,
            LiveRaceConfigurationService configurationService) {

        this.myTeamService = myTeamService;

        this.pitService = pitService;

        this.configurationService = configurationService;
    }

    public LivePitTimerDto getPitTimer() {

        LiveMyTeamDto myTeam =
                myTeamService.getMyTeam();

        if (!myTeam.selected()) {

            return hidden();
        }

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        if (!configuration.configured()) {

            return hidden();
        }

        if (myTeam.connectionGeneration()
                != configuration.connectionGeneration()) {

            return hidden();
        }

        long minimumMillis =
                configuration.configuration()
                        .minPitSeconds() * 1000L;

        LivePitStop activeStop =
                pitService.getActivePitStop(
                        myTeam.participantId()
                );

        LivePitStateDto pitState =
                pitService.getPitState();

        if (activeStop != null) {

            if (!matchesContext(
                    activeStop,
                    myTeam,
                    configuration
            )) {

                return hidden();
            }

            if (!myTeam.available()
                    || !pitState.dataAvailable()) {

                return unavailable(
                        activeStop,
                        minimumMillis
                );
            }

            return createActiveTimer(
                    activeStop,
                    minimumMillis
            );
        }

        LivePitStop completedStop =
                pitService.getLastCompletedPitStop(
                        myTeam.participantId()
                );

        if (completedStop == null

                || !matchesContext(
                completedStop,
                myTeam,
                configuration
        )) {

            return hidden();
        }

        Duration completedAge =
                Duration.between(
                        completedStop.completionDetectedAt() != null
                                ? completedStop.completionDetectedAt()
                                : completedStop.completionTimestamp(),
                        Instant.now()
                );

        if (completedAge.isNegative()

                || completedAge.compareTo(
                Duration.ofSeconds(
                        COMPLETED_DISPLAY_SECONDS
                )
        ) > 0) {

            return hidden();
        }

        return createCompletedTimer(
                completedStop,
                minimumMillis
        );
    }

    private boolean matchesContext(
            LivePitStop stop,
            LiveMyTeamDto myTeam,
            LiveRaceConfigurationDto configuration) {

        return stop.connectionGeneration()
                == myTeam.connectionGeneration()

                && stop.connectionGeneration()
                == configuration.connectionGeneration()

                && Objects.equals(
                stop.sessionId(),
                configuration.sessionId()
        );
    }

    // ==================================================
    // ACTIVE PIT TIMER
    // ==================================================

    private LivePitTimerDto createActiveTimer(
            LivePitStop stop,
            long minimumMillis) {

        Instant now = Instant.now();

        boolean estimated = stop.isInternalTimerEstimated();

        Instant timerStart = stop.internalTimerStart();

        long elapsedMillis = Math.max(
                0L,
                Duration.between(
                        timerStart,
                        now
                ).toMillis()
        );

        Long remainingMillis = estimated

                ? null

                : Math.max(
                0L,
                minimumMillis - elapsedMillis
        );

        LivePitTimerDto.Status status;

        if (estimated) {

            status =
                    LivePitTimerDto.Status.ESTIMATED;

        } else if (elapsedMillis >= minimumMillis) {

            status =
                    LivePitTimerDto.Status.MINIMUM_REACHED;

        } else {

            status =
                    LivePitTimerDto.Status.BELOW_MINIMUM;
        }

        return new LivePitTimerDto(

                true,

                true,

                stop.pitStopId(),

                stop.participantId(),

                stop.teamName(),

                stop.outgoingKartNumber(),

                elapsedMillis,

                minimumMillis,

                remainingMillis,

                false,

                estimated,

                status
        );
    }

    // ==================================================
    // COMPLETED PIT TIMER
    // ==================================================

    private LivePitTimerDto createCompletedTimer(
            LivePitStop stop,
            long minimumMillis) {

        Long elapsedMillis =
                stop.pitLapTimeMillis();

        if (elapsedMillis == null
                || elapsedMillis <= 0) {

            return createRecoveredTimer(
                    stop,
                    minimumMillis
            );
        }

        boolean valid =
                elapsedMillis >= minimumMillis;

        return new LivePitTimerDto(

                true,

                true,

                stop.pitStopId(),

                stop.participantId(),

                stop.teamName(),

                stop.outgoingKartNumber(),

                elapsedMillis,

                minimumMillis,

                Math.max(
                        0L,
                        minimumMillis - elapsedMillis
                ),

                true,

                false,

                valid

                        ? LivePitTimerDto.Status.COMPLETED_VALID

                        : LivePitTimerDto.Status.COMPLETED_INVALID,

                stop.internalElapsedMillis(),

                stop.isInternalTimerEstimated()
        );
    }

    private LivePitTimerDto createRecoveredTimer(
            LivePitStop stop,
            long minimumMillis) {

        return new LivePitTimerDto(

                true,

                false,

                stop.pitStopId(),

                stop.participantId(),

                stop.teamName(),

                stop.outgoingKartNumber(),

                null,

                minimumMillis,

                null,

                true,

                false,

                LivePitTimerDto.Status.DATA_UNAVAILABLE
        );
    }

    // ==================================================
    // UNAVAILABLE AND HIDDEN STATES
    // ==================================================

    private LivePitTimerDto unavailable(
            LivePitStop stop,
            long minimumMillis) {

        return new LivePitTimerDto(

                true,

                false,

                stop.pitStopId(),

                stop.participantId(),

                stop.teamName(),

                stop.outgoingKartNumber(),

                null,

                minimumMillis,

                null,

                false,

                true,

                LivePitTimerDto.Status.DATA_UNAVAILABLE
        );
    }

    private LivePitTimerDto hidden() {

        return new LivePitTimerDto(

                false,

                false,

                null,

                null,

                null,

                null,

                null,

                null,

                null,

                false,

                false,

                LivePitTimerDto.Status.HIDDEN
        );
    }
}