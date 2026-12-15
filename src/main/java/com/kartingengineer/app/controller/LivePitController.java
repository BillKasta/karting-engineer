package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LivePitStateDto;
import com.kartingengineer.app.dto.LivePitStopRequest;

import com.kartingengineer.app.model.LivePitStop;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveKartStatisticsService;
import com.kartingengineer.app.service.LivePitService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/live/pits")
public class LivePitController {

    private final LivePitService livePitService;

    private final LiveKartStatisticsService
            liveKartStatisticsService;

    private final DashboardModeService
            dashboardModeService;

    private final TimingProviderManager
            timingProviderManager;

    public LivePitController(

            LivePitService livePitService,

            LiveKartStatisticsService liveKartStatisticsService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager) {

        this.livePitService = livePitService;

        this.liveKartStatisticsService =
                liveKartStatisticsService;

        this.dashboardModeService =
                dashboardModeService;

        this.timingProviderManager =
                timingProviderManager;
    }

    @GetMapping
    public LivePitStateDto getPitState() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveKartStatisticsService
                    .getPitStateWithStatistics();
        }
    }

    @PostMapping("/stop")
    public LivePitStop performPitStop(
            @RequestBody LivePitStopRequest request) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return livePitService.performPitStop(
                    request
            );
        }
    }

    @GetMapping("/history")
    public List<LivePitStop> getHistory() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return livePitService.getPitStopHistory();
        }
    }

    @GetMapping("/active/{participantId}")
    public ResponseEntity<LivePitStop> getActivePitStop(
            @PathVariable String participantId) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            LivePitStop pitStop =
                    livePitService.getActivePitStop(
                            participantId
                    );

            if (pitStop == null) {

                return ResponseEntity.noContent()
                        .build();
            }

            return ResponseEntity.ok(pitStop);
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