package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.PitStopCounterDto;
import com.kartingengineer.app.service.PitStopCounterService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/my-team/pit-counter")
public class PitStopCounterController {

    private final PitStopCounterService
            pitStopCounterService;

    public PitStopCounterController(
            PitStopCounterService pitStopCounterService) {

        this.pitStopCounterService =
                pitStopCounterService;
    }

    @GetMapping
    public PitStopCounterDto getPitStopCounter() {

        return pitStopCounterService
                .getPitStopCounter();
    }
}