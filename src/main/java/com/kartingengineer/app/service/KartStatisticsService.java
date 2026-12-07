package com.kartingengineer.app.service;

import com.kartingengineer.app.model.Kart;
import com.kartingengineer.app.model.KartStint;
import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;

@Service
public class KartStatisticsService {

    private final SimulationService simulationService;

    private final PitLaneService pitLaneService;

    public KartStatisticsService(
            SimulationService simulationService,
            PitLaneService pitLaneService) {

        this.simulationService = simulationService;

        this.pitLaneService = pitLaneService;
    }

    public KartStint calculateStint(
            PitStop currentPitStop,
            List<Lap> allLaps,
            List<PitStop> pitStopHistory) {

        int teamId = currentPitStop.teamId();

        int kartNumber =
                currentPitStop.incomingKartNumber();

        int currentPitLap =
                currentPitStop.lapNumber();

        PitStop previousPitStop = pitStopHistory
                .stream()

                .filter(pitStop ->
                        pitStop.teamId() == teamId
                )

                .filter(PitStop::isCompleted)

                .filter(pitStop ->
                        pitStop.lapNumber() < currentPitLap
                )

                .max(Comparator.comparingInt(
                        PitStop::lapNumber
                ))

                .orElse(null);

        int previousPitLap = previousPitStop == null

                ? 0

                : previousPitStop.lapNumber();

        long stintStartTime = previousPitStop == null

                ? 0L

                : previousPitStop.completionRaceTimeMillis();

        List<Lap> validLaps = allLaps
                .stream()

                .filter(lap ->
                        lap.getTeamId() == teamId
                )

                .filter(lap ->
                        lap.getKartNumber() == kartNumber
                )

                .filter(lap ->
                        lap.getLapNumber() > previousPitLap
                )

                .filter(lap ->
                        lap.getLapNumber() < currentPitLap
                )

                .filter(lap ->
                        !lap.isPitLap()
                )

                .toList();

        Long bestLap = validLaps
                .stream()

                .map(Lap::getLapTimeMillis)

                .min(Long::compareTo)

                .orElse(null);

        Double averageLap = validLaps.isEmpty()

                ? null

                : validLaps.stream()

                .mapToLong(Lap::getLapTimeMillis)

                .average()

                .orElseThrow();

        return new KartStint(

                kartNumber,

                teamId,

                validLaps.size(),

                bestLap,

                averageLap,

                stintStartTime,

                currentPitStop.entryRaceTimeMillis()
        );
    }

    public List<KartStint> getKartStintHistory(
            int kartNumber) {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            try {

                Kart kart =
                        pitLaneService.getKartForSwap(
                                kartNumber
                        );

                return kart.getStintHistory();

            } catch (IllegalArgumentException exception) {

                throw new ResponseStatusException(

                        HttpStatus.NOT_FOUND,

                        "Kart not found: " + kartNumber
                );
            }
        }
    }

    public KartStint getLastKartStint(
            int kartNumber) {

        List<KartStint> history =
                getKartStintHistory(kartNumber);

        if (history.isEmpty()) {

            return null;
        }

        return history.getLast();
    }
}
