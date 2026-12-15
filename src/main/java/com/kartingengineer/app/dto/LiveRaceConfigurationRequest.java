package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.LiveRaceConfiguration;

public record LiveRaceConfigurationRequest(

        Long connectionGeneration,

        String sessionId,

        String sessionName,

        LiveRaceConfiguration configuration

) {
}