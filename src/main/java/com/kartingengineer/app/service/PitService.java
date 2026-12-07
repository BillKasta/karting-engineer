package com.kartingengineer.app.service;

import com.kartingengineer.app.model.Kart;
import com.kartingengineer.app.model.KartStint;
import com.kartingengineer.app.model.PitLane;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.model.TeamStatus;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class PitService {

    private final SimulationService simulationService;

    private final RaceConfigurationService
            raceConfigurationService;

    private final PitLaneService pitLaneService;

    private final KartStatisticsService
            kartStatisticsService;

    public PitService(
            SimulationService simulationService,
            RaceConfigurationService raceConfigurationService,
            PitLaneService pitLaneService,
            KartStatisticsService kartStatisticsService) {

        this.simulationService = simulationService;

        this.raceConfigurationService =
                raceConfigurationService;

        this.pitLaneService = pitLaneService;

        this.kartStatisticsService =
                kartStatisticsService;
    }

    public PitStop performPitStop(
            int teamId,
            int laneNumber) {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            engine.update();

            Race race = engine.getRace();

            RaceConfiguration configuration =
                    raceConfigurationService
                            .getConfiguration();

            if (configuration == null) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Race configuration is required"
                );
            }

            if (race.getStatus() != RaceStatus.RUNNING) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Race must be running"
                );
            }

            Team team = race.getTeams()

                    .stream()

                    .filter(existingTeam ->
                            existingTeam.getId() == teamId
                    )

                    .findFirst()

                    .orElseThrow(() ->
                            new ResponseStatusException(

                                    HttpStatus.NOT_FOUND,

                                    "Team not found"
                            )
                    );

            if (team.getStatus() == TeamStatus.IN_PIT) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Team is already in pit"
                );
            }

            int laneCount =
                    configuration.pitLaneCount();

            if (laneNumber < 1 || laneNumber > laneCount) {

                throw new ResponseStatusException(

                        HttpStatus.BAD_REQUEST,

                        "Invalid pit lane"
                );
            }

            PitLane lane =
                    pitLaneService.getLaneForSwap(laneNumber);

            if (lane.isEmpty()) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Selected pit lane is empty"
                );
            }

            Kart incomingKart =
                    pitLaneService.getKartForSwap(
                            team.getKartNumber()
                    );

            if (pitLaneService.isKartInPit(
                    incomingKart.getKartNumber())) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Incoming kart is already in pit"
                );
            }

            Kart outgoingKart =
                    lane.getNextKart();

            boolean alreadyAssigned = race.getTeams()

                    .stream()

                    .anyMatch(existingTeam ->

                            existingTeam.getKartNumber()
                                    == outgoingKart.getKartNumber()
                    );

            if (alreadyAssigned) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Outgoing kart is already assigned"
                );
            }

            PitStop pitStop;

            try {

                pitStop = engine.beginPitStop(

                        teamId,

                        laneNumber,

                        outgoingKart.getKartNumber(),

                        configuration.minPitSeconds()
                );

            } catch (IllegalStateException exception) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        exception.getMessage()
                );
            }

            KartStint completedStint =
                    kartStatisticsService.calculateStint(

                            pitStop,

                            engine.getAllLaps(),

                            engine.getPitStopHistory()
                    );

            incomingKart.addStint(completedStint);

            lane.releaseNextKart();

            lane.addKart(incomingKart);

            return pitStop;
        }
    }

    public List<PitStop> getPitStopHistory() {

        return simulationService

                .getEngine()

                .getPitStopHistory();
    }

    public PitStop getActivePitStop(int teamId) {

        return simulationService

                .getEngine()

                .getActivePitStop(teamId);
    }
}