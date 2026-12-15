package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.LiveRaceConfiguration;

public record LiveRacePreparationDto(

        Status status,
        LiveRaceConfiguration draft,
        LiveRaceConfigurationDto activeConfiguration,
        String message

) {

    public enum Status {

        NOT_CONFIGURED,
        WAITING_FOR_RACE,
        VALIDATION_REQUIRED,
        CONFIGURATION_CONFLICT,
        ACTIVE
    }
}