package com.kartingengineer.app.dto;

public record TimingRow(

        int position,
        int teamId,
        String teamName,
        int kartNumber,
        int totalLaps,

        Long lastLapMillis,
        Long bestLapMillis,

        Long gapMillis,
        int gapLaps,

        Long intervalMillis,
        int intervalLaps

) {
}
