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

    private final Object raceLock;

    public TimingProviderManager(
            SimulationService simulationService) {

        this.simulationProvider =
                simulationService.getEngine();

        this.raceLock = simulationProvider;
    }

    public Object getRaceLock() {

        return raceLock;
    }

    public TimingDataProvider getActiveProvider() {

        return simulationProvider;
    }

    public String getProviderName() {

        return getActiveProvider().getProviderName();
    }

    public int getSimulationSpeed() {

        synchronized (raceLock) {

            return simulationProvider.getSimulationSpeed();
        }
    }

    public void update() {

        synchronized (raceLock) {

            simulationProvider.update();
        }
    }

    public Race getRace() {

        synchronized (raceLock) {

            return getActiveProvider().getRace();
        }
    }

    public List<Lap> getAllLaps() {

        synchronized (raceLock) {

            return List.copyOf(
                    getActiveProvider().getAllLaps()
            );
        }
    }

    public List<PitStop> getPitStopHistory() {

        synchronized (raceLock) {

            return List.copyOf(
                    simulationProvider.getPitStopHistory()
            );
        }
    }

    public PitStop getActivePitStop(int teamId) {

        synchronized (raceLock) {

            return simulationProvider.getActivePitStop(teamId);
        }
    }

    public PitStop beginPitStop(
            int teamId,
            int laneNumber,
            int newKartNumber,
            int minimumPitSeconds) {

        synchronized (raceLock) {

            return simulationProvider.beginPitStop(
                    teamId,
                    laneNumber,
                    newKartNumber,
                    minimumPitSeconds
            );
        }
    }

    public RaceData getRaceData() {

        synchronized (raceLock) {

            TimingDataProvider provider =
                    getActiveProvider();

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