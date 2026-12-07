package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.StintStatus;

public record StintStatusDto(

        boolean visible,

        Integer teamId,

        String teamName,

        Integer kartNumber,

        int stintNumber,

        long startRaceTimeMillis,

        long elapsedMillis,

        Long minimumMillis,

        Long maximumMillis,

        Long remainingToMinimumMillis,

        Long remainingToMaximumMillis,

        boolean minimumReached,

        boolean maximumReached,

        boolean inPit,

        StintStatus status

) {
}
