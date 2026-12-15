package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveMyTeamDto;
import com.kartingengineer.app.dto.LiveMyTeamSelectionRequest;
import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;
import java.util.Optional;

@Service
public class LiveMyTeamService {

    private final LiveParticipantService
            liveParticipantService;

    private String selectedParticipantId;

    private long selectedGeneration = -1;

    private TimingProviderType selectedProvider;

    private String selectedSessionId;

    private String selectedSessionName;

    public LiveMyTeamService(
            LiveParticipantService liveParticipantService) {

        this.liveParticipantService =
                liveParticipantService;
    }

    public synchronized LiveMyTeamDto selectTeam(
            LiveMyTeamSelectionRequest request) {

        if (request == null
                || request.participantId() == null
                || request.participantId().isBlank()
                || request.connectionGeneration() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Participant ID and connection generation are required"
            );
        }

        LiveParticipantSnapshot snapshot =
                liveParticipantService
                        .getParticipantSnapshot();

        validateSelectionContext(snapshot);

        if (!snapshot.dataAvailable()
                || snapshot.connectionStatus()
                != ConnectionStatus.CONNECTED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live timing data is unavailable"
            );
        }

        if (request.connectionGeneration()
                != snapshot.connectionGeneration()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live timing connection has changed"
            );
        }

        if (!Objects.equals(
                request.sessionId(),
                snapshot.sessionId()
        ) || !Objects.equals(
                request.sessionName(),
                snapshot.sessionName()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live race session has changed"
            );
        }

        LiveParticipantDto participant =
                findParticipant(
                        snapshot,
                        request.participantId()
                ).orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Live participant not found"
                        )
                );

        selectedParticipantId =
                participant.participantId();

        selectedGeneration =
                snapshot.connectionGeneration();

        selectedProvider =
                snapshot.providerType();

        selectedSessionId =
                snapshot.sessionId();

        selectedSessionName =
                snapshot.sessionName();

        return createSelectedDto(participant);
    }

    public synchronized LiveMyTeamDto getMyTeam() {

        LiveParticipantSnapshot snapshot =
                liveParticipantService
                        .getParticipantSnapshot();

        validateSelectionContext(snapshot);

        if (selectedParticipantId == null) {

            return createUnselectedDto(snapshot);
        }

        if (!snapshot.dataAvailable()
                || snapshot.connectionStatus()
                != ConnectionStatus.CONNECTED) {

            return createUnavailableDto();
        }

        return findParticipant(
                snapshot,
                selectedParticipantId
        )

                .map(this::createSelectedDto)

                .orElseGet(
                        this::createUnavailableDto
                );
    }

    public synchronized LiveMyTeamDto clearSelection() {

        resetSelection();

        LiveParticipantSnapshot snapshot =
                liveParticipantService
                        .getParticipantSnapshot();

        return createUnselectedDto(snapshot);
    }

    private void validateSelectionContext(
            LiveParticipantSnapshot snapshot) {

        if (selectedParticipantId == null) {

            return;
        }

        boolean connectionChanged =
                selectedGeneration
                        != snapshot.connectionGeneration();

        boolean providerChanged =
                selectedProvider
                        != snapshot.providerType();

        if (connectionChanged || providerChanged) {

            resetSelection();

            return;
        }

        if (!snapshot.dataAvailable()) {

            return;
        }

        boolean sessionIdChanged =
                selectedSessionId != null
                        && snapshot.sessionId() != null
                        && !Objects.equals(
                        selectedSessionId,
                        snapshot.sessionId()
                );

        boolean sessionNameChanged =
                (selectedSessionId == null
                        || snapshot.sessionId() == null)
                        && selectedSessionName != null
                        && snapshot.sessionName() != null
                        && !Objects.equals(
                        selectedSessionName,
                        snapshot.sessionName()
                );

        if (sessionIdChanged || sessionNameChanged) {

            resetSelection();

            return;
        }

        if (selectedSessionId == null
                && snapshot.sessionId() != null) {

            selectedSessionId =
                    snapshot.sessionId();
        }

        if (snapshot.sessionName() != null) {

            selectedSessionName =
                    snapshot.sessionName();
        }
    }

    private Optional<LiveParticipantDto> findParticipant(

            LiveParticipantSnapshot snapshot,

            String participantId) {

        return snapshot.participants()

                .stream()

                .filter(participant ->
                        participant.participantId()
                                .equals(participantId)
                )

                .findFirst();
    }

    private LiveMyTeamDto createSelectedDto(
            LiveParticipantDto participant) {

        return new LiveMyTeamDto(

                true,

                true,

                selectedGeneration,

                selectedProvider,

                selectedSessionId,

                selectedParticipantId,

                participant.teamName(),

                participant.driverName(),

                participant.kartNumber(),

                participant.position(),

                participant.totalLaps()
        );
    }

    private LiveMyTeamDto createUnavailableDto() {

        return new LiveMyTeamDto(

                true,

                false,

                selectedGeneration,

                selectedProvider,

                selectedSessionId,

                selectedParticipantId,

                null,

                null,

                null,

                null,

                null
        );
    }

    private LiveMyTeamDto createUnselectedDto(
            LiveParticipantSnapshot snapshot) {

        return new LiveMyTeamDto(

                false,

                false,

                snapshot.connectionGeneration(),

                snapshot.providerType(),

                snapshot.sessionId(),

                null,

                null,

                null,

                null,

                null,

                null
        );
    }

    private void resetSelection() {

        selectedParticipantId = null;

        selectedGeneration = -1;

        selectedProvider = null;

        selectedSessionId = null;

        selectedSessionName = null;
    }
}