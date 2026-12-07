package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.PitLaneDto;
import com.kartingengineer.app.service.PitLaneService;
import com.kartingengineer.app.service.SimulationService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pits")
public class PitLaneController {

    private final PitLaneService pitLaneService;

    private final SimulationService simulationService;

    public PitLaneController(
            PitLaneService pitLaneService,
            SimulationService simulationService) {

        this.pitLaneService = pitLaneService;

        this.simulationService = simulationService;
    }

    @GetMapping("/lanes")
    public List<PitLaneDto> getPitLanes() {

        return pitLaneService.getPitLanes();
    }

    @GetMapping("/summary")
    public Map<String, Integer> getPitSummary() {

        synchronized (simulationService.getEngine()) {

            return Map.of(

                    "totalKarts",
                    pitLaneService.getTotalKartCount(),

                    "trackKarts",
                    pitLaneService.getTrackKartCount(),

                    "pitKarts",
                    pitLaneService.getPitKartCount(),

                    "pitLanes",
                    pitLaneService.getPitLanes().size()
            );
        }
    }
}