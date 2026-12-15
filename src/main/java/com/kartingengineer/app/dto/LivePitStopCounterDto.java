package com.kartingengineer.app.dto;

public record LivePitStopCounterDto(

        boolean visible,

        boolean dataAvailable,

        long connectionGeneration,

        String sessionId,

        String participantId,

        String teamName,

        Integer requiredPitStops,

        int completedPitStops,

        int validPitStops,

        int invalidPitStops,

        int unverifiedPitStops,

        int activePitStops,

        int remainingPitStops,

        boolean requirementCompleted

) {
}