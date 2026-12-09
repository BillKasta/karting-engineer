package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.PitLaneDto;
import com.kartingengineer.app.service.PitLaneService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pits")
public class PitLaneController {

    private final PitLaneService pitLaneService;

    private final TimingProviderManager timingProviderManager;

    public PitLaneController(
            PitLaneService pitLaneService,
            TimingProviderManager timingProviderManager) {

        this.pitLaneService = pitLaneService;

        this.timingProviderManager = timingProviderManager;
    }

    @GetMapping("/lanes")
    public List<PitLaneDto> getPitLanes() {

        return pitLaneService.getPitLanes();
    }

    @GetMapping("/summary")
    public Map<String, Integer> getPitSummary() {

        synchronized (timingProviderManager.getActiveProvider()) {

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