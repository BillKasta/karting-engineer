package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.PitWarningDto;
import com.kartingengineer.app.service.PitWarningService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pits/warning")
public class PitWarningController {

    private final PitWarningService pitWarningService;

    public PitWarningController(
            PitWarningService pitWarningService) {

        this.pitWarningService = pitWarningService;
    }

    @GetMapping("/{teamId}")
    public PitWarningDto checkPitWarning(

            @PathVariable("teamId") int teamId) {

        return pitWarningService
                .checkPitWarning(teamId);
    }
}
