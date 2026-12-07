package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.TimingRow;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.service.SimulationService;
import com.kartingengineer.app.service.TimingService;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/timing")
public class TimingController {

    private final TimingService timingService;
    private final SimulationService simulationService;

    public TimingController(
            TimingService timingService,
            SimulationService simulationService) {

        this.timingService = timingService;
        this.simulationService = simulationService;
    }

    @GetMapping("/standings")
    public List<TimingRow> getStandings() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        Race race;
        List<Lap> laps;

        synchronized (engine) {

            race = engine.getRace();
            laps = engine.getAllLaps();
        }

        return timingService.calculateStandings(race, laps);
    }
}
