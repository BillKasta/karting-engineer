package com.kartingengineer.app.controller;

import com.kartingengineer.app.model.LiveLap;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveLapHistoryService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/live/laps")
public class LiveLapHistoryController {

    private final LiveLapHistoryService liveLapHistoryService;

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public LiveLapHistoryController(

            LiveLapHistoryService liveLapHistoryService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager) {

        this.liveLapHistoryService =
                liveLapHistoryService;

        this.dashboardModeService =
                dashboardModeService;

        this.timingProviderManager =
                timingProviderManager;
    }

    @GetMapping
    public List<LiveLap> getAllLaps() {

        synchronized (timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveLapHistoryService.getAllLaps();
        }
    }

    @GetMapping("/participant/{participantId}")
    public List<LiveLap> getParticipantLaps(
            @PathVariable String participantId) {

        synchronized (timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveLapHistoryService
                    .getParticipantLaps(participantId);
        }
    }

    @GetMapping("/kart/{kartNumber}")
    public List<LiveLap> getKartLaps(
            @PathVariable int kartNumber) {

        synchronized (timingProviderManager.getRaceLock()) {

            requireLiveMode();

            if (kartNumber < 0) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid kart number"
                );
            }

            return liveLapHistoryService
                    .getKartLaps(kartNumber);
        }
    }

    private void requireLiveMode() {

        if (!dashboardModeService.isLiveMode()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Select Live Mode first"
            );
        }
    }
}