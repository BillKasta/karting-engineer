package com.kartingengineer.app.model;

import java.time.Instant;

public record LiveKartStint(

        long connectionGeneration,

        String sessionId,

        long pitStopId,

        String participantId,

        String teamName,

        int kartNumber,

        int recordedLaps,

        Long bestLapMillis,

        Double averageLapMillis,

        Integer firstRecordedLapNumber,

        Integer lastRecordedLapNumber,

        Instant recordedAt

) {
}