package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;

import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveParticipantService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/live/participants")
public class LiveParticipantController {

    private final LiveParticipantService
            liveParticipantService;

    private final DashboardModeService
            dashboardModeService;

    private final TimingProviderManager
            timingProviderManager;

    public LiveParticipantController(
            LiveParticipantService liveParticipantService,
            DashboardModeService dashboardModeService,
            TimingProviderManager timingProviderManager) {

        this.liveParticipantService =
                liveParticipantService;

        this.dashboardModeService =
                dashboardModeService;

        this.timingProviderManager =
                timingProviderManager;
    }

    @GetMapping
    public LiveParticipantSnapshot getParticipants() {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveParticipantService
                    .getParticipantSnapshot();
        }
    }

    @GetMapping("/{participantId}")
    public LiveParticipantDto getParticipant(
            @PathVariable String participantId) {

        synchronized (
                timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return liveParticipantService

                    .getParticipant(participantId)

                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    "Live participant not found"
                            )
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