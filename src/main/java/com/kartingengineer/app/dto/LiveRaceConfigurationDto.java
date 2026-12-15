package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.TimingProviderType;

public record LiveRaceConfigurationDto(

        boolean configured,

        long connectionGeneration,

        TimingProviderType providerType,

        String sessionId,

        String sessionName,

        LiveRaceConfiguration configuration

) {
}