package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveTimingEntry;

import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class LiveParticipantService {

    private final LiveConnectionService liveConnectionService;

    public LiveParticipantService(
            LiveConnectionService liveConnectionService) {

        this.liveConnectionService =
                liveConnectionService;
    }

    public LiveParticipantSnapshot getParticipantSnapshot() {

        LiveConnectionService.LiveConnectionState state =
                liveConnectionService.getConnectionState();

        return createParticipantSnapshot(state);
    }

    public List<LiveParticipantDto> getParticipants() {

        return getParticipantSnapshot()
                .participants();
    }

    public Optional<LiveParticipantDto> getParticipant(
            String participantId) {

        if (participantId == null
                || participantId.isBlank()) {

            return Optional.empty();
        }

        return getParticipants()

                .stream()

                .filter(participant ->
                        participant.participantId()
                                .equals(participantId)
                )

                .findFirst();
    }

    private LiveParticipantSnapshot createParticipantSnapshot(
            LiveConnectionService.LiveConnectionState state) {

        LiveRaceSnapshot snapshot =
                state.snapshot();

        ConnectionStatus connectionStatus =
                state.connectionInfo().status();

        if (snapshot == null
                || connectionStatus
                != ConnectionStatus.CONNECTED
                || snapshot.providerType()
                != state.connectionInfo().providerType()) {

            return new LiveParticipantSnapshot(

                    state.connectionGeneration(),

                    state.connectionInfo().providerType(),

                    connectionStatus,

                    null,

                    null,

                    null,

                    false,

                    List.of()
            );
        }

        List<LiveParticipantDto> participants =
                snapshot.entries()

                        .stream()

                        .map(entry ->
                                convertParticipant(
                                        snapshot,
                                        entry
                                )
                        )

                        .sorted(
                                Comparator.comparing(
                                        LiveParticipantDto::position,

                                        Comparator.nullsLast(
                                                Comparator.naturalOrder()
                                        )
                                )
                        )

                        .toList();

        return new LiveParticipantSnapshot(

                state.connectionGeneration(),

                snapshot.providerType(),

                connectionStatus,

                snapshot.sessionId(),

                snapshot.sessionName(),

                snapshot.receivedAt(),

                true,

                participants
        );
    }

    private LiveParticipantDto convertParticipant(
            LiveRaceSnapshot snapshot,
            LiveTimingEntry entry) {

        return new LiveParticipantDto(

                snapshot.providerType(),

                entry.participantId(),

                entry.teamName(),

                entry.driverName(),

                entry.position(),

                entry.kartNumber(),

                entry.totalLaps(),

                entry.lastLapMillis(),

                entry.bestLapMillis(),

                entry.inPit()
        );
    }
}