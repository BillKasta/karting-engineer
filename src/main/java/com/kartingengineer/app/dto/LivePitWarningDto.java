package com.kartingengineer.app.dto;

public record LivePitWarningDto(

        boolean warningRequired,

        String participantId,

        String teamName,

        Integer kartNumber,

        Long elapsedMillis,

        Long minimumMillis,

        Long remainingMillis,

        boolean estimated,

        String message

) {
}