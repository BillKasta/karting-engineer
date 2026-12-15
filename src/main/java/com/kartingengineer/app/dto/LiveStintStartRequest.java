package com.kartingengineer.app.dto;

public record LiveStintStartRequest(

        Long connectionGeneration,
        String sessionId,
        String sessionName,
        String participantId,
        Long elapsedSeconds

) {
}