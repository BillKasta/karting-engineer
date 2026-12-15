package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.*;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveStintMonitoringService;
import com.kartingengineer.app.service.LiveStintWarningService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/live")
public class LiveStintController {

    private final LiveStintMonitoringService stintService;

    private final LiveStintWarningService warningService;

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public LiveStintController(

            LiveStintMonitoringService stintService,

            LiveStintWarningService warningService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager) {

        this.stintService = stintService;

        this.warningService = warningService;

        this.dashboardModeService = dashboardModeService;

        this.timingProviderManager = timingProviderManager;
    }

    @GetMapping("/my-team/stint")
    public LiveStintStatusDto getMyTeamStint() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return stintService.getMyTeamStint();
        }
    }

    @PostMapping("/my-team/stint/start")
    public LiveStintStatusDto setStintStart(

            @RequestBody LiveStintStartRequest request) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return stintService.setManualStart(request);
        }
    }

    @GetMapping("/my-team/stint-warnings")
    public List<LiveStintWarningDto> getMyTeamWarnings() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return warningService.getMyTeamWarnings();
        }
    }

    @GetMapping("/pits/warning/{participantId}")
    public LivePitWarningDto getPitWarning(

            @PathVariable String participantId) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return warningService.getPitWarning(
                    participantId
            );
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