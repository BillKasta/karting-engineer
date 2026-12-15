package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LivePitStopCounterDto;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LivePitStopCounterService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/live/my-team/pit-counter")
public class LivePitStopCounterController {

    private final LivePitStopCounterService counterService;

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public LivePitStopCounterController(

            LivePitStopCounterService counterService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager) {

        this.counterService = counterService;

        this.dashboardModeService = dashboardModeService;

        this.timingProviderManager = timingProviderManager;
    }

    @GetMapping
    public LivePitStopCounterDto getPitStopCounter() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            if (!dashboardModeService.isLiveMode()) {

                throw new ResponseStatusException(

                        HttpStatus.CONFLICT,

                        "Select Live Mode first"
                );
            }

            return counterService.getPitStopCounter();
        }
    }
}