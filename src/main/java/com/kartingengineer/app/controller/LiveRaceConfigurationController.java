package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LiveRaceConfigurationDto;
import com.kartingengineer.app.dto.LiveRaceConfigurationRequest;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveRaceConfigurationService;
import com.kartingengineer.app.service.LivePitService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/live/configuration")
public class LiveRaceConfigurationController {

    private final LiveRaceConfigurationService
            liveRaceConfigurationService;

    private final DashboardModeService
            dashboardModeService;

    private final TimingProviderManager
            timingProviderManager;

    private final LivePitService livePitService;

    public LiveRaceConfigurationController(

            LiveRaceConfigurationService liveRaceConfigurationService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager,

            LivePitService livePitService) {

        this.liveRaceConfigurationService =
                liveRaceConfigurationService;

        this.dashboardModeService =
                dashboardModeService;

        this.timingProviderManager =
                timingProviderManager;

        this.livePitService =
                livePitService;
    }

    @GetMapping
    public LiveRaceConfigurationDto getConfiguration() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveRaceConfigurationService
                    .getConfiguration();
        }
    }

    @PostMapping
    public LiveRaceConfigurationDto configure(
            @RequestBody LiveRaceConfigurationRequest request) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveRaceConfigurationService
                    .configure(request);
        }
    }

    @DeleteMapping
    public LiveRaceConfigurationDto clearConfiguration() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            if (livePitService.hasPitStopHistory()) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Configuration cannot be cleared after pit stops"
                );
            }

            return liveRaceConfigurationService
                    .clearConfiguration();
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