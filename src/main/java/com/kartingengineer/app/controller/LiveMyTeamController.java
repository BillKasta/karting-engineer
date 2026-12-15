package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LiveMyTeamDto;
import com.kartingengineer.app.dto.LiveMyTeamSelectionRequest;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveMyTeamService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/live/my-team")
public class LiveMyTeamController {

    private final LiveMyTeamService
            liveMyTeamService;

    private final DashboardModeService
            dashboardModeService;

    private final TimingProviderManager
            timingProviderManager;

    public LiveMyTeamController(

            LiveMyTeamService liveMyTeamService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager) {

        this.liveMyTeamService =
                liveMyTeamService;

        this.dashboardModeService =
                dashboardModeService;

        this.timingProviderManager =
                timingProviderManager;
    }

    @GetMapping
    public LiveMyTeamDto getMyTeam() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveMyTeamService.getMyTeam();
        }
    }

    @PostMapping("/select")
    public LiveMyTeamDto selectTeam(
            @RequestBody LiveMyTeamSelectionRequest request) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveMyTeamService
                    .selectTeam(request);
        }
    }

    @DeleteMapping
    public LiveMyTeamDto clearSelection() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveMyTeamService
                    .clearSelection();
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