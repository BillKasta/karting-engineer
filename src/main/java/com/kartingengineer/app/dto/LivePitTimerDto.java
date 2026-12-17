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

        Status status,

        Long internalElapsedMillis,

        boolean internalEstimated

) {

    public LivePitTimerDto(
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
            Status status) {

        this(
                visible,
                dataAvailable,
                pitStopId,
                participantId,
                teamName,
                kartNumber,
                elapsedMillis,
                minimumMillis,
                remainingMillis,
                completed,
                estimated,
                status,
                null,
                false
        );
    }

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