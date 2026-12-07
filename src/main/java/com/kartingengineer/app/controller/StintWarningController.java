package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.StintWarningDto;
import com.kartingengineer.app.service.StintWarningService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/my-team/stint-warnings")
public class StintWarningController {

    private final StintWarningService
            stintWarningService;

    public StintWarningController(
            StintWarningService stintWarningService) {

        this.stintWarningService =
                stintWarningService;
    }

    @GetMapping
    public List<StintWarningDto> getMyTeamWarnings() {

        return stintWarningService
                .getMyTeamWarnings();
    }
}