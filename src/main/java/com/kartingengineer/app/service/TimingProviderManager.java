package com.kartingengineer.app.service;

import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.provider.TimingDataProvider;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TimingProviderManager {

    private final TimingDataProvider simulationProvider;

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