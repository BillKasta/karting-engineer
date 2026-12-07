package com.kartingengineer.app.dto;

public record PitWarningDto(

        boolean warningRequired,

        int teamId,

        String teamName,

        int kartNumber,

        int stintNumber,

        long elapsedMillis,

        Long minimumMillis,

        long remainingMillis,

        String message

) {
}
