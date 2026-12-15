package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LiveRacePreparationDto;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.service.LiveRacePreparationService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/live/configuration/preparation")
public class LiveRacePreparationController {

    private final LiveRacePreparationService preparationService;

    public LiveRacePreparationController(
            LiveRacePreparationService preparationService) {

        this.preparationService = preparationService;
    }

    @GetMapping
    public LiveRacePreparationDto getPreparationState() {

        return preparationService.getPreparationState();
    }

    @PostMapping
    public LiveRacePreparationDto saveConfiguration(
            @RequestBody LiveRaceConfiguration configuration) {

        return preparationService.saveConfiguration(configuration);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearDraft() {

        preparationService.clearDraft();
    }
}