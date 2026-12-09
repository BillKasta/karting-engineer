package com.kartingengineer.app.service;

import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.provider.TimingDataProvider;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TimingProviderManager {

    private final RaceSimulationEngine simulationProvider;

    public TimingProviderManager(
            SimulationService simulationService) {

        this.simulationProvider =
                simulationService.getEngine();
    }

    public TimingDataProvider getActiveProvider() {

        return simulationProvider;
    }

    public String getProviderName() {

        return getActiveProvider().getProviderName();
    }

    public void update() {

        simulationProvider.update();
    }

    public Race getRace() {

        return getActiveProvider().getRace();
    }

    public List<Lap> getAllLaps() {

        return getActiveProvider().getAllLaps();
    }

    public List<PitStop> getPitStopHistory() {

        return simulationProvider.getPitStopHistory();
    }

    public PitStop getActivePitStop(int teamId) {

        return simulationProvider.getActivePitStop(teamId);
    }

    public PitStop beginPitStop(
            int teamId,
            int laneNumber,
            int newKartNumber,
            int minimumPitSeconds) {

        return simulationProvider.beginPitStop(
                teamId,
                laneNumber,
                newKartNumber,
                minimumPitSeconds
        );
    }

    public RaceData getRaceData() {

        TimingDataProvider provider =
                getActiveProvider();

        synchronized (provider) {

            return new RaceData(
                    provider.getRace(),
                    provider.getAllLaps()
            );
        }
    }

    public record RaceData(
            Race race,
            List<Lap> laps
    ) {

        public RaceData {

            laps = List.copyOf(laps);
        }
    }
}