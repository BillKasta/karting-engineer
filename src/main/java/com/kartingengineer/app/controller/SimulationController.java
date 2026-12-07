package com.kartingengineer.app.controller;

import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.service.MyTeamService;
import com.kartingengineer.app.service.PitLaneService;
import com.kartingengineer.app.service.RaceConfigurationService;
import com.kartingengineer.app.service.SimulationService;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final SimulationService simulationService;

    private final RaceConfigurationService
            raceConfigurationService;

    private final PitLaneService pitLaneService;

    private final MyTeamService myTeamService;

    public SimulationController(
            SimulationService simulationService,
            RaceConfigurationService raceConfigurationService,
            PitLaneService pitLaneService,
            MyTeamService myTeamService) {

        this.simulationService = simulationService;

        this.raceConfigurationService =
                raceConfigurationService;

        this.pitLaneService = pitLaneService;

        this.myTeamService = myTeamService;
    }

    @PostMapping("/start")
    public Race start() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            RaceConfiguration configuration =
                    raceConfigurationService
                            .getConfiguration();

            if (configuration == null) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Race configuration is required before starting"
                );
            }

            Race race = engine.getRace();

            if (race.getStatus() != RaceStatus.NOT_STARTED) {

                return race;
            }

            Map<Integer, Long> paceOffsets =
                    new HashMap<>();

            for (Team team : race.getTeams()) {

                int kartNumber =
                        team.getKartNumber();

                paceOffsets.put(

                        kartNumber,

                        pitLaneService.getKartPaceOffset(
                                kartNumber
                        )
                );
            }

            for (List<Integer> lane
                    : configuration.initialPitKarts()) {

                for (Integer kartNumber : lane) {

                    paceOffsets.put(

                            kartNumber,

                            pitLaneService.getKartPaceOffset(
                                    kartNumber
                            )
                    );
                }
            }

            engine.configureKartPaces(paceOffsets);

            engine.start();

            return engine.getRace();
        }
    }

    @PostMapping("/pause")
    public Race pause() {

        simulationService.getEngine().pause();

        return simulationService.getEngine().getRace();
    }

    @PostMapping("/resume")
    public Race resume() {

        simulationService.getEngine().resume();

        return simulationService.getEngine().getRace();
    }

    @PostMapping("/reset")
    public Race reset() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            engine.reset();

            raceConfigurationService.clearConfiguration();

            myTeamService.clearSelection();

            return engine.getRace();
        }
    }

    @PostMapping("/speed/{speed}")
    public Race setSpeed(
            @PathVariable("speed") int speed) {

        if (speed != 1 && speed != 2
                && speed != 5 && speed != 10) {

            throw new ResponseStatusException(

                    HttpStatus.BAD_REQUEST,

                    "Allowed speeds: 1, 2, 5, 10"
            );
        }

        simulationService.getEngine()
                .setSimulationSpeed(speed);

        return simulationService.getEngine().getRace();
    }

    @GetMapping("/race")
    public Race getRace() {

        return simulationService.getEngine().getRace();
    }

    @GetMapping("/laps")
    public List<Lap> getLaps() {

        return simulationService.getEngine().getAllLaps();
    }

    @GetMapping("/laps/{teamId}")
    public List<Lap> getTeamLaps(
            @PathVariable("teamId") int teamId) {

        return simulationService

                .getEngine()

                .getTeamLaps(teamId);
    }
}