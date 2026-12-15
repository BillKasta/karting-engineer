package com.kartingengineer.app.dto;

public record LiveStintWarningDto(

        String warningId,

        String participantId,

        String teamName,

        Integer kartNumber,

        Integer stintNumber,

        WarningType warningType,

        long elapsedMillis,

        long maximumMillis,

        long remainingMillis,

        boolean estimated,

        String message

) {

    public enum WarningType {

        TWO_MINUTES_REMAINING,

        ONE_MINUTE_REMAINING,

        MAXIMUM_REACHED
    }
}