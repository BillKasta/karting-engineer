package com.kartingengineer.app.dto;

public record LiveMyTeamSelectionRequest(

        String participantId,

        Long connectionGeneration,

        String sessionId,

        String sessionName

) {
}