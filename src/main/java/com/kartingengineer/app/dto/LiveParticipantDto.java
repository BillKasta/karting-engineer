package com.kartingengineer.app.dto;

import com.kartingengineer.app.provider.common.TimingProviderType;

public record LiveParticipantDto(

        TimingProviderType providerType,

        String participantId,

        String teamName,

        String driverName,

        Integer position,

        Integer kartNumber,

        Integer totalLaps,

        Long lastLapMillis,

        Long bestLapMillis,

        Boolean inPit

) {
}