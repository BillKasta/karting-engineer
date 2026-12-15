package com.kartingengineer.app.dto;

public record LivePitTimerDto(

        boolean visible,

        boolean dataAvailable,

        Long pitStopId,

        String participantId,

        String teamName,

        Integer kartNumber,

        Long elapsedMillis,

        Long minimumMillis,

        Long remainingMillis,

        boolean completed,

        boolean estimated,

        Status status

) {

    public enum Status {

        HIDDEN,

        DATA_UNAVAILABLE,

        ESTIMATED,

        BELOW_MINIMUM,

        MINIMUM_REACHED,

        COMPLETED_VALID,

        COMPLETED_INVALID
    }
}