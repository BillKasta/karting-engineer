package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.dto.PitTimerDto;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.PitTimerStatus;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class PitTimerService {

    private static final long COMPLETED_VISIBLE_NANOS =
            TimeUnit.SECONDS.toNanos(5);

    private final SimulationService simulationService;

    private final RaceConfigurationService
            raceConfigurationService;

    private final MyTeamService myTeamService;

    private final Map<Integer, CompletedPitDisplay>
            completedPitDisplays = new HashMap<>();

    private RaceConfiguration observedConfiguration;

    public PitTimerService(
            SimulationService simulationService,
            RaceConfigurationService raceConfigurationService,
            MyTeamService myTeamService) {

        this.simulationService = simulationService;

        this.raceConfigurationService =
                raceConfigurationService;

        this.myTeamService = myTeamService;
    }

    @Scheduled(fixedDelay = 50)
    public void monitorCompletedPitStops() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            refreshCompletedPitStops(engine);
        }
    }

    private void refreshCompletedPitStops(
            RaceSimulationEngine engine) {

        RaceConfiguration configuration =
                raceConfigurationService.getConfiguration();

        if (configuration != observedConfiguration) {

            completedPitDisplays.clear();

            observedConfiguration = configuration;
        }

        if (configuration == null) {

            completedPitDisplays.clear();

            return;
        }

        long currentNanoTime = System.nanoTime();

        Map<Integer, PitStop> latestCompletedStops =
                new HashMap<>();

        for (PitStop pitStop : engine.getPitStopHistory()) {

            if (!pitStop.isCompleted()) {

                continue;
            }

            latestCompletedStops.merge(

                    pitStop.teamId(),

                    pitStop,

                    (previous, current) ->

                            current.lapNumber()
                                    > previous.lapNumber()

                                    ? current

                                    : previous
            );
        }

        for (PitStop pitStop
                : latestCompletedStops.values()) {

            CompletedPitDisplay existingDisplay =
                    completedPitDisplays.get(
                            pitStop.teamId()
                    );

            if (existingDisplay == null

                    || !existingDisplay
                    .pitStop()
                    .equals(pitStop)) {

                completedPitDisplays.put(

                        pitStop.teamId(),

                        new CompletedPitDisplay(

                                pitStop,

                                currentNanoTime
                        )
                );
            }
        }
    }

    public PitTimerDto getPitTimer() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            engine.update();

            refreshCompletedPitStops(engine);

            MyTeamDto myTeam =
                    myTeamService.getMyTeam();

            RaceConfiguration configuration =
                    raceConfigurationService
                            .getConfiguration();

            if (!myTeam.selected()
                    || configuration == null) {

                return hiddenTimer();
            }

            int teamId = myTeam.teamId();

            long minimumMillis =
                    configuration.minPitSeconds() * 1000L;

            Race race = engine.getRace();

            PitStop activePitStop =
                    engine.getActivePitStop(teamId);

            if (activePitStop != null) {

                long elapsedMillis = Math.max(

                        0L,

                        race.getElapsedTimeMillis()

                                - activePitStop
                                .lapStartRaceTimeMillis()
                );

                long remainingMillis = Math.max(

                        0L,

                        minimumMillis - elapsedMillis
                );

                PitTimerStatus status =

                        elapsedMillis >= minimumMillis

                                ? PitTimerStatus.MINIMUM_REACHED

                                : PitTimerStatus.BELOW_MINIMUM;

                return new PitTimerDto(

                        true,

                        teamId,

                        activePitStop.outgoingKartNumber(),

                        elapsedMillis,

                        minimumMillis,

                        remainingMillis,

                        false,

                        status
                );
            }

            CompletedPitDisplay completedDisplay =
                    completedPitDisplays.get(teamId);

            if (completedDisplay == null) {

                return hiddenTimer();
            }

            long visibleDuration =

                    System.nanoTime()

                            - completedDisplay
                            .observedAtNanos();

            if (visibleDuration >= COMPLETED_VISIBLE_NANOS) {

                return hiddenTimer();
            }

            PitStop completedPitStop =
                    completedDisplay.pitStop();

            long finalPitTime =
                    completedPitStop.pitLapTimeMillis();

            long remainingMillis = Math.max(

                    0L,

                    minimumMillis - finalPitTime
            );

            PitTimerStatus status =

                    finalPitTime >= minimumMillis

                            ? PitTimerStatus.COMPLETED_VALID

                            : PitTimerStatus.COMPLETED_INVALID;

            return new PitTimerDto(

                    true,

                    teamId,

                    completedPitStop.outgoingKartNumber(),

                    finalPitTime,

                    minimumMillis,

                    remainingMillis,

                    true,

                    status
            );
        }
    }

    private PitTimerDto hiddenTimer() {

        return new PitTimerDto(

                false,

                null,

                null,

                0L,

                0L,

                0L,

                false,

                PitTimerStatus.HIDDEN
        );
    }

    private record CompletedPitDisplay(

            PitStop pitStop,

            long observedAtNanos

    ) {
    }
}
