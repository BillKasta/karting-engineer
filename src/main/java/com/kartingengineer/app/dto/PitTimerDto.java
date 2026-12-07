package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.PitTimerStatus;

public record PitTimerDto(

        boolean visible,

        Integer teamId,

        Integer kartNumber,

        long elapsedMillis,

        long minimumMillis,

        long remainingMillis,

        boolean completed,

        PitTimerStatus status

) {
}
