package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LivePitTimerDto;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LivePitTimerService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/live/my-team/pit-timer")
public class LivePitTimerController {

    private final LivePitTimerService pitTimerService;

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public LivePitTimerController(
            LivePitTimerService pitTimerService,
            DashboardModeService dashboardModeService,
            TimingProviderManager timingProviderManager) {

        this.pitTimerService = pitTimerService;

        this.dashboardModeService = dashboardModeService;

        this.timingProviderManager = timingProviderManager;
    }

    @GetMapping
    public LivePitTimerDto getPitTimer() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            if (!dashboardModeService.isLiveMode()) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Select Live Mode first"
                );
            }

            return pitTimerService.getPitTimer();
        }
    }
}