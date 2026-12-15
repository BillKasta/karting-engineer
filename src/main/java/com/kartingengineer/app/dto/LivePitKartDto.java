package com.kartingengineer.app.dto;

public record LivePitKartDto(

        int kartNumber,

        Long bestLapMillis,

        Double averageLapMillis,

        int recordedLaps

) {
}