package com.kartingengineer.app.dto;

import com.kartingengineer.app.provider.common.TimingProviderType;
import com.kartingengineer.app.provider.common.ConnectionStatus;

import java.time.Instant;
import java.util.List;

public record LiveParticipantSnapshot(

        long connectionGeneration,

        TimingProviderType providerType,

        ConnectionStatus connectionStatus,

        String sessionId,

        String sessionName,

        Instant receivedAt,

        boolean dataAvailable,

        List<LiveParticipantDto> participants

) {

    public LiveParticipantSnapshot {

        participants = List.copyOf(participants);
    }

    public int participantCount() {

        return participants.size();
    }
}