package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.StintStatus;

public record StintWarningDto(

        String warningId,

        int teamId,

        String teamName,

        int kartNumber,

        int stintNumber,

        StintStatus warningType,

        long elapsedMillis,

        long maximumMillis,

        long remainingMillis,

        long triggerStintMillis,

        String message

) {
}