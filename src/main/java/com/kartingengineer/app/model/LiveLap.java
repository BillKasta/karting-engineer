package com.kartingengineer.app.model;

import com.kartingengineer.app.provider.common.TimingProviderType;

import java.time.Instant;

public record LiveLap(

        long connectionGeneration,

        TimingProviderType providerType,

        String sessionId,

        String participantId,

        Integer kartNumber,

        int lapNumber,

        long lapTimeMillis,

        Long raceElapsedTimeMillis,

        Instant receivedAt,

        Instant lastLapTimestamp

) {

    public LiveLap {

        if (participantId == null
                || participantId.isBlank()) {

            throw new IllegalArgumentException(
                    "Participant ID is required"
            );
        }

        if (lapNumber <= 0) {

            throw new IllegalArgumentException(
                    "Lap number must be positive"
            );
        }

        if (lapTimeMillis <= 0) {

            throw new IllegalArgumentException(
                    "Lap time must be positive"
            );
        }
    }
}