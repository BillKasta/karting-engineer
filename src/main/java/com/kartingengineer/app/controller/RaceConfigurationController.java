package com.kartingengineer.app.controller;

import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.service.RaceConfigurationService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/race/configuration")
public class RaceConfigurationController {

    private final RaceConfigurationService
            raceConfigurationService;

    public RaceConfigurationController(
            RaceConfigurationService raceConfigurationService) {

        this.raceConfigurationService =
                raceConfigurationService;
    }

    @PostMapping
    public RaceConfiguration configureRace(
            @RequestBody RaceConfiguration configuration) {

        return raceConfigurationService.configure(
                configuration
        );
    }

    @GetMapping
    public ResponseEntity<RaceConfiguration>
    getConfiguration() {

        RaceConfiguration configuration =
                raceConfigurationService.getConfiguration();

        if (configuration == null) {

            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(configuration);
    }
}