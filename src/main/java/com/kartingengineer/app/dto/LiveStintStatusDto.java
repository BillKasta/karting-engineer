package com.kartingengineer.app.dto;

public record LiveStintStatusDto(

        boolean visible,
        boolean dataAvailable,
        boolean estimated,

        long connectionGeneration,
        String sessionId,

        String participantId,
        String teamName,
        Integer kartNumber,

        Integer stintNumber,
        String stintKey,

        Long elapsedMillis,
        Long minimumMillis,
        Long maximumMillis,

        Long remainingToMinimumMillis,
        Long remainingToMaximumMillis,

        Boolean minimumReached,
        Boolean maximumReached,

        Status status

) {

    public enum Status {

        HIDDEN,
        DATA_UNAVAILABLE,
        UNKNOWN_START,
        BELOW_MINIMUM,
        WITHIN_LIMITS,
        TWO_MINUTES_REMAINING,
        ONE_MINUTE_REMAINING,
        MAXIMUM_REACHED,
        MAXIMUM_EXCEEDED,
        IN_PIT,
        PAUSED,
        FINISHED
    }
}