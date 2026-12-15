package com.kartingengineer.app.controller;

import com.kartingengineer.app.model.LiveKartStint;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveKartStatisticsService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/live/karts")
public class LiveKartStatisticsController {

    private final LiveKartStatisticsService statisticsService;

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public LiveKartStatisticsController(

            LiveKartStatisticsService statisticsService,

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager) {

        this.statisticsService = statisticsService;

        this.dashboardModeService = dashboardModeService;

        this.timingProviderManager = timingProviderManager;
    }

    @GetMapping("/{kartNumber}/history")
    public List<LiveKartStint> getKartHistory(
            @PathVariable int kartNumber) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            validateKartNumber(kartNumber);

            return statisticsService
                    .getKartStintHistory(kartNumber);
        }
    }

    @GetMapping("/{kartNumber}/last-stint")
    public ResponseEntity<LiveKartStint> getLastStint(
            @PathVariable int kartNumber) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            validateKartNumber(kartNumber);

            return statisticsService

                    .getLastStint(kartNumber)

                    .map(ResponseEntity::ok)

                    .orElseGet(() ->
                            ResponseEntity.noContent()
                                    .build()
                    );
        }
    }

    private void validateKartNumber(
            int kartNumber) {

        if (kartNumber <= 0) {

            throw new ResponseStatusException(

                    HttpStatus.BAD_REQUEST,

                    "Invalid kart number"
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