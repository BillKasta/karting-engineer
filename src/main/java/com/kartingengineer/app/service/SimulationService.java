package com.kartingengineer.app.service;

import com.kartingengineer.app.simulation.RaceSimulationEngine;
import com.kartingengineer.app.simulation.SimulationConfig;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class SimulationService {

    private final RaceSimulationEngine engine;

    public SimulationService() {

        SimulationConfig config = new SimulationConfig(
                9,
                120,
                52000L,
                54000L,
                10,
                42L
        );

        this.engine = new RaceSimulationEngine(config);
    }

    @Scheduled(fixedDelay = 50)
    public void updateSimulation() {

        engine.update();
    }

    public RaceSimulationEngine getEngine() {

        return engine;
    }
}
