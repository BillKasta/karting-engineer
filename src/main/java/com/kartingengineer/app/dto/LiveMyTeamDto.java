package com.kartingengineer.app.dto;

import com.kartingengineer.app.provider.common.TimingProviderType;

public record LiveMyTeamDto(

        boolean selected,

        boolean available,

        long connectionGeneration,

        TimingProviderType providerType,

        String sessionId,

        String participantId,

        String teamName,

        String driverName,

        Integer kartNumber,

        Integer position,

        Integer totalLaps

) {
}