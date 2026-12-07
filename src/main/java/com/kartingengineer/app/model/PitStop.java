package com.kartingengineer.app.model;

public record PitStop(

        int teamId,

        int laneNumber,

        int incomingKartNumber,

        int outgoingKartNumber,

        int lapNumber,

        long lapStartRaceTimeMillis,

        long entryRaceTimeMillis,

        Long completionRaceTimeMillis,

        Long pitLapTimeMillis

) {

    public boolean isCompleted() {

        return completionRaceTimeMillis != null;
    }
}