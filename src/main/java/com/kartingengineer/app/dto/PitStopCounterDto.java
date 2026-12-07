package com.kartingengineer.app.dto;

public record PitStopCounterDto(

        boolean visible,

        Integer teamId,

        Integer requiredPitStops,

        int completedPitStops,

        int remainingPitStops,

        boolean requirementCompleted

) {
}