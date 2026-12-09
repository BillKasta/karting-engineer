package com.kartingengineer.app.provider.common;

import java.time.Instant;

public record LiveTimingEntry(

        String participantId,

        String teamName,

        String driverName,

        Integer position,

        Integer kartNumber,

        Integer totalLaps,

        Long lastLapMillis,

        Long bestLapMillis,

        LiveTimingGap gap,

        LiveTimingGap interval,

        Boolean inPit,

        Instant lastLapTimestamp

) {

    public LiveTimingEntry {

        if (participantId == null
                || participantId.isBlank()) {

            throw new IllegalArgumentException(
                    "Participant ID is required"
            );
        }

        if (position != null && position <= 0) {

            throw new IllegalArgumentException(
                    "Position must be positive"
            );
        }

        if (kartNumber != null && kartNumber < 0) {

            throw new IllegalArgumentException(
                    "Kart number cannot be negative"
            );
        }

        if (totalLaps != null && totalLaps < 0) {

            throw new IllegalArgumentException(
                    "Total laps cannot be negative"
            );
        }

        if (lastLapMillis != null
                && lastLapMillis <= 0) {

            throw new IllegalArgumentException(
                    "Last lap time must be positive"
            );
        }

        if (bestLapMillis != null
                && bestLapMillis <= 0) {

            throw new IllegalArgumentException(
                    "Best lap time must be positive"
            );
        }
    }
}