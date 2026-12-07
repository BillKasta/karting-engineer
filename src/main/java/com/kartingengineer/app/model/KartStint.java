package com.kartingengineer.app.model;

public record KartStint(

        int kartNumber,

        int teamId,

        int validLaps,

        Long bestLapMillis,

        Double averageLapMillis,

        long startRaceTimeMillis,

        long endRaceTimeMillis

) {
}