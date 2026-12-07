package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.StintStatusDto;
import com.kartingengineer.app.service.StintMonitoringService;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class StintMonitoringController {

    private final StintMonitoringService
            stintMonitoringService;

    public StintMonitoringController(
            StintMonitoringService stintMonitoringService) {

        this.stintMonitoringService =
                stintMonitoringService;
    }

    @GetMapping("/my-team/stint")
    public StintStatusDto getMyTeamStint() {

        return stintMonitoringService
                .getMyTeamStint();
    }

    @GetMapping("/stints/{teamId}")
    public StintStatusDto getTeamStint(

            @PathVariable("teamId") int teamId) {

        return stintMonitoringService
                .getTeamStint(teamId);
    }

    @GetMapping("/stints")
    public List<StintStatusDto> getAllTeamStints() {

        return stintMonitoringService
                .getAllTeamStints();
    }
}