package com.kartingengineer.app.service;

import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class RaceConfigurationService {

    private static final int MAX_PIT_LANES = 10;

    private static final int DEFAULT_KARTS_PER_LANE = 3;

    private final SimulationService simulationService;

    private RaceConfiguration configuration;

    public RaceConfigurationService(
            SimulationService simulationService) {

        this.simulationService = simulationService;
    }

    public RaceConfiguration configure(
            RaceConfiguration requestedConfiguration) {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            Race race = engine.getRace();

            if (race.getStatus() != RaceStatus.NOT_STARTED) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Race has already started"
                );
            }

            validateConfiguration(requestedConfiguration);

            List<List<Integer>> initialPitKarts;

            if (requestedConfiguration
                    .automaticKartGeneration()) {

                initialPitKarts = generatePitKarts(

                        requestedConfiguration.pitLaneCount(),

                        race
                );

            } else {

                initialPitKarts = validateManualPitKarts(

                        requestedConfiguration,

                        race
                );
            }

            configuration = new RaceConfiguration(

                    requestedConfiguration.pitLaneCount(),

                    requestedConfiguration.minStintMinutes(),

                    requestedConfiguration.maxStintMinutes(),

                    requestedConfiguration.minPitSeconds(),

                    requestedConfiguration.minimumPitStops(),

                    requestedConfiguration
                            .automaticKartGeneration(),

                    initialPitKarts
            );

            return configuration;
        }
    }

    private void validateConfiguration(
            RaceConfiguration config) {

        if (config == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Race configuration is required"
            );
        }

        if (config.pitLaneCount() == null
                || config.pitLaneCount() < 1
                || config.pitLaneCount() > MAX_PIT_LANES) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Pit lane count must be between 1 and 10"
            );
        }

        if (config.minPitSeconds() == null
                || config.minPitSeconds() <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum pit time must be greater than zero"
            );
        }

        if (config.minStintMinutes() != null
                && config.minStintMinutes() <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum stint time must be positive"
            );
        }

        if (config.maxStintMinutes() != null
                && config.maxStintMinutes() <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum stint time must be positive"
            );
        }

        if (config.minStintMinutes() != null
                && config.maxStintMinutes() != null
                && config.minStintMinutes()
                > config.maxStintMinutes()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum stint cannot exceed maximum stint"
            );
        }

        if (config.minimumPitStops() != null
                && config.minimumPitStops() < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum pit stops cannot be negative"
            );
        }

        if (config.automaticKartGeneration() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Kart initialization mode is required"
            );
        }
    }

    private List<List<Integer>> generatePitKarts(
            int laneCount,
            Race race) {

        Set<Integer> usedKartNumbers =
                new HashSet<>();

        for (Team team : race.getTeams()) {

            usedKartNumbers.add(
                    team.getKartNumber()
            );
        }

        List<List<Integer>> lanes =
                new ArrayList<>();

        int nextKartNumber = 1;

        for (int i = 0; i < laneCount; i++) {

            List<Integer> lane = new ArrayList<>();

            for (int j = 0;
                 j < DEFAULT_KARTS_PER_LANE;
                 j++) {

                while (usedKartNumbers.contains(
                        nextKartNumber)) {

                    nextKartNumber++;
                }

                lane.add(nextKartNumber);

                usedKartNumbers.add(nextKartNumber);

                nextKartNumber++;
            }

            lanes.add(List.copyOf(lane));
        }

        return List.copyOf(lanes);
    }

    private List<List<Integer>> validateManualPitKarts(
            RaceConfiguration config,
            Race race) {

        List<List<Integer>> requestedLanes =
                config.initialPitKarts();

        if (requestedLanes == null
                || requestedLanes.size()
                != config.pitLaneCount()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Initial kart lanes must match pit lane count"
            );
        }

        Set<Integer> usedKartNumbers =
                new HashSet<>();

        for (Team team : race.getTeams()) {

            usedKartNumbers.add(
                    team.getKartNumber()
            );
        }

        List<List<Integer>> validatedLanes =
                new ArrayList<>();

        for (List<Integer> lane : requestedLanes) {

            if (lane == null || lane.isEmpty()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Each pit lane must contain at least one kart"
                );
            }

            List<Integer> validatedLane =
                    new ArrayList<>();

            for (Integer kartNumber : lane) {

                if (kartNumber == null || kartNumber <= 0) {

                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Kart numbers must be positive"
                    );
                }

                if (!usedKartNumbers.add(kartNumber)) {

                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Duplicate kart number: " + kartNumber
                    );
                }

                validatedLane.add(kartNumber);
            }

            validatedLanes.add(
                    List.copyOf(validatedLane)
            );
        }

        return List.copyOf(validatedLanes);
    }

    public RaceConfiguration getConfiguration() {

        synchronized (simulationService.getEngine()) {

            return configuration;
        }
    }

    public boolean isConfigured() {

        synchronized (simulationService.getEngine()) {

            return configuration != null;
        }
    }

    public void clearConfiguration() {

        synchronized (simulationService.getEngine()) {

            configuration = null;
        }
    }
}