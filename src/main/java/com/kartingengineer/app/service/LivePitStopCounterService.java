package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveMyTeamDto;
import com.kartingengineer.app.dto.LivePitStateDto;
import com.kartingengineer.app.dto.LivePitStopCounterDto;
import com.kartingengineer.app.dto.LiveRaceConfigurationDto;

import com.kartingengineer.app.model.LivePitStop;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Service
public class LivePitStopCounterService {

    private final LiveMyTeamService myTeamService;

    private final LivePitService pitService;

    private final LiveRaceConfigurationService configurationService;

    public LivePitStopCounterService(

            LiveMyTeamService myTeamService,

            LivePitService pitService,

            LiveRaceConfigurationService configurationService) {

        this.myTeamService = myTeamService;

        this.pitService = pitService;

        this.configurationService = configurationService;
    }

    public LivePitStopCounterDto getPitStopCounter() {

        LiveMyTeamDto myTeam =
                myTeamService.getMyTeam();

        LiveRaceConfigurationDto configuration =
                configurationService.getConfiguration();

        if (!myTeam.selected()
                || !configuration.configured()) {

            return hidden();
        }

        if (myTeam.connectionGeneration()
                != configuration.connectionGeneration()

                || myTeam.providerType()
                != configuration.providerType()

                || !Objects.equals(
                myTeam.sessionId(),
                configuration.sessionId()
        )) {

            return hidden();
        }

        Integer requiredPitStops =
                configuration.configuration()
                        .minimumPitStops();

        if (requiredPitStops == null) {

            return hidden();
        }

        long minimumPitMillis =
                configuration.configuration()
                        .minPitSeconds() * 1000L;

        LivePitStateDto pitState =
                pitService.getPitState();

        List<LivePitStop> pitStops =
                pitService.getPitStopHistory();

        if (!pitState.configured()

                || pitState.connectionGeneration()
                != myTeam.connectionGeneration()

                || !Objects.equals(
                pitState.sessionId(),
                myTeam.sessionId()
        )) {

            return hidden();
        }

        int completedPitStops = 0;

        int validPitStops = 0;

        int invalidPitStops = 0;

        int unverifiedPitStops = 0;

        int activePitStops = 0;

        for (LivePitStop stop : pitStops) {

            if (!belongsToMyTeam(stop, myTeam)) {

                continue;
            }

            if (!stop.isCompleted()) {

                activePitStops++;

                continue;
            }

            completedPitStops++;

            Long pitLapTime =
                    stop.pitLapTimeMillis();

            if (pitLapTime == null
                    || pitLapTime <= 0) {

                unverifiedPitStops++;

                continue;
            }

            if (pitLapTime >= minimumPitMillis) {

                validPitStops++;

            } else {

                invalidPitStops++;
            }
        }

        int remainingPitStops = Math.max(

                0,

                requiredPitStops - validPitStops
        );

        boolean requirementCompleted =
                validPitStops >= requiredPitStops;

        boolean dataAvailable =
                myTeam.available()
                        && pitState.dataAvailable();

        return new LivePitStopCounterDto(

                true,

                dataAvailable,

                myTeam.connectionGeneration(),

                myTeam.sessionId(),

                myTeam.participantId(),

                myTeam.teamName(),

                requiredPitStops,

                completedPitStops,

                validPitStops,

                invalidPitStops,

                unverifiedPitStops,

                activePitStops,

                remainingPitStops,

                requirementCompleted
        );
    }

    private boolean belongsToMyTeam(

            LivePitStop stop,

            LiveMyTeamDto myTeam) {

        return stop.connectionGeneration()
                == myTeam.connectionGeneration()

                && Objects.equals(

                stop.sessionId(),

                myTeam.sessionId()
        )

                && Objects.equals(

                stop.participantId(),

                myTeam.participantId()
        );
    }

    private LivePitStopCounterDto hidden() {

        return new LivePitStopCounterDto(

                false,

                false,

                -1L,

                null,

                null,

                null,

                null,

                0,

                0,

                0,

                0,

                0,

                0,

                false
        );
    }
}