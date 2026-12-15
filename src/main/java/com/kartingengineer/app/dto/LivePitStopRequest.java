package com.kartingengineer.app.dto;

public record LivePitStopRequest(

        Long connectionGeneration,

        String sessionId,

        String sessionName,

        String participantId,

        Integer laneNumber,

        Integer expectedKartNumber,

        Integer expectedTotalLaps

) {
}