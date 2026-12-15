package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.model.LiveRaceConfiguration;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class LiveRaceConfigurationValidator {

    public void validateConfiguration(
            LiveRaceConfiguration configuration) {

        if (configuration == null) {
            throw badRequest("Race configuration is required");
        }

        Integer laneCount = configuration.pitLaneCount();

        if (laneCount == null || laneCount < 1 || laneCount > 10) {
            throw badRequest("Pit lane count must be between 1 and 10");
        }

        Integer minPitSeconds = configuration.minPitSeconds();

        if (minPitSeconds == null || minPitSeconds <= 0) {
            throw badRequest("Minimum pit time must be positive");
        }

        Integer minimum = configuration.minStintMinutes();
        Integer maximum = configuration.maxStintMinutes();

        if (minimum != null && minimum <= 0) {
            throw badRequest("Minimum stint must be positive");
        }

        if (maximum != null && maximum <= 0) {
            throw badRequest("Maximum stint must be positive");
        }

        if (minimum != null && maximum != null
                && minimum > maximum) {

            throw badRequest(
                    "Minimum stint cannot exceed maximum stint"
            );
        }

        Integer requiredStops = configuration.minimumPitStops();

        if (requiredStops != null && requiredStops < 0) {
            throw badRequest(
                    "Minimum pit stops cannot be negative"
            );
        }

        List<List<Integer>> lanes =
                configuration.initialPitKarts();

        if (lanes == null || lanes.size() != laneCount) {
            throw badRequest(
                    "Initial pit lanes must match lane count"
            );
        }

        Set<Integer> usedKarts = new HashSet<>();

        for (List<Integer> lane : lanes) {

            if (lane == null || lane.isEmpty()) {
                throw badRequest(
                        "Every pit lane must contain at least one kart"
                );
            }

            for (Integer kart : lane) {

                if (kart == null || kart <= 0) {
                    throw badRequest(
                            "Kart numbers must be positive"
                    );
                }

                if (!usedKarts.add(kart)) {
                    throw badRequest(
                            "Duplicate pit kart number: " + kart
                    );
                }
            }
        }
    }

    public void validateParticipants(
            LiveRaceConfiguration configuration,
            List<LiveParticipantDto> participants) {

        Set<Integer> activeKarts = new HashSet<>();

        for (LiveParticipantDto participant : participants) {

            Integer kart = participant.kartNumber();

            if (kart == null || kart <= 0) {
                throw conflict(
                        "A participant has an unknown kart number"
                );
            }

            if (!activeKarts.add(kart)) {
                throw conflict(
                        "Duplicate active kart number: " + kart
                );
            }
        }

        for (List<Integer> lane :
                configuration.initialPitKarts()) {

            for (Integer kart : lane) {

                if (activeKarts.contains(kart)) {
                    throw conflict(
                            "Kart " + kart
                                    + " is already assigned to a participant"
                    );
                }
            }
        }
    }

    private ResponseStatusException badRequest(String message) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    private ResponseStatusException conflict(String message) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }
}