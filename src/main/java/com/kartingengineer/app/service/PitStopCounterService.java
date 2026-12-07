package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.dto.PitStopCounterDto;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.stereotype.Service;

@Service
public class PitStopCounterService {

    private final SimulationService simulationService;

    private final RaceConfigurationService
            raceConfigurationService;

    private final MyTeamService myTeamService;

    public PitStopCounterService(
            SimulationService simulationService,
            RaceConfigurationService raceConfigurationService,
            MyTeamService myTeamService) {

        this.simulationService = simulationService;

        this.raceConfigurationService =
                raceConfigurationService;

        this.myTeamService = myTeamService;
    }

    public PitStopCounterDto getPitStopCounter() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            RaceConfiguration configuration =
                    raceConfigurationService
                            .getConfiguration();

            MyTeamDto myTeam =
                    myTeamService.getMyTeam();

            if (configuration == null
                    || configuration.minimumPitStops() == null
                    || !myTeam.selected()) {

                return hiddenCounter();
            }

            int teamId = myTeam.teamId();

            int requiredPitStops =
                    configuration.minimumPitStops();

            long minimumPitMillis =
                    configuration.minPitSeconds() * 1000L;

            int completedPitStops = (int) engine
                    .getPitStopHistory()

                    .stream()

                    .filter(pitStop ->
                            pitStop.teamId() == teamId
                    )

                    .filter(PitStop::isCompleted)

                    .filter(pitStop ->
                            pitStop.pitLapTimeMillis() != null
                    )

                    .filter(pitStop ->
                            pitStop.pitLapTimeMillis()
                                    >= minimumPitMillis
                    )

                    .count();

            int remainingPitStops = Math.max(

                    0,

                    requiredPitStops - completedPitStops
            );

            boolean requirementCompleted =
                    remainingPitStops == 0;

            return new PitStopCounterDto(

                    true,

                    teamId,

                    requiredPitStops,

                    completedPitStops,

                    remainingPitStops,

                    requirementCompleted
            );
        }
    }

    private PitStopCounterDto hiddenCounter() {

        return new PitStopCounterDto(

                false,

                null,

                null,

                0,

                0,

                false
        );
    }
}