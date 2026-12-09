package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.TimingRow;
import com.kartingengineer.app.service.TimingProviderManager;
import com.kartingengineer.app.service.TimingService;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/timing")
public class TimingController {

    private final TimingService timingService;

    private final TimingProviderManager
            timingProviderManager;

    public TimingController(
            TimingService timingService,
            TimingProviderManager timingProviderManager) {

        this.timingService = timingService;

        this.timingProviderManager =
                timingProviderManager;
    }

    @GetMapping("/standings")
    public List<TimingRow> getStandings() {

        TimingProviderManager.RaceData raceData =
                timingProviderManager.getRaceData();

        return timingService.calculateStandings(
                raceData.race(),
                raceData.laps()
        );
    }
}