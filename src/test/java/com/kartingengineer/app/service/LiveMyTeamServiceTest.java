package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveMyTeamDto;
import com.kartingengineer.app.dto.LiveMyTeamSelectionRequest;
import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveMyTeamServiceTest {

    private LiveParticipantService participantService;

    private LiveMyTeamService service;

    @BeforeEach
    void setUp() {

        participantService =
                mock(LiveParticipantService.class);

        service =
                new LiveMyTeamService(
                        participantService
                );

        configureSnapshot(

                1L,

                "race-1",

                createParticipant(
                        "29",
                        13,
                        4
                )
        );
    }

    private LiveParticipantDto createParticipant(

            String participantId,

            int kartNumber,

            int position) {

        return new LiveParticipantDto(

                TimingProviderType.PIXELCOM,

                participantId,

                "Team " + participantId,

                null,

                position,

                kartNumber,

                20,

                53000L,

                52000L,

                null
        );
    }

    private void configureSnapshot(

            long generation,

            String sessionId,

            LiveParticipantDto... participants) {

        when(
                participantService.getParticipantSnapshot()
        ).thenReturn(

                new LiveParticipantSnapshot(

                        generation,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.CONNECTED,

                        sessionId,

                        "Endurance Race",

                        Instant.now(),

                        true,

                        List.of(participants)
                )
        );
    }

    private LiveMyTeamSelectionRequest createRequest(

            String participantId,

            long generation,

            String sessionId) {

        return new LiveMyTeamSelectionRequest(

                participantId,

                generation,

                sessionId,

                "Endurance Race"
        );
    }

    private void selectDefaultTeam() {

        service.selectTeam(

                createRequest(
                        "29",
                        1L,
                        "race-1"
                )
        );
    }

    @Test
    void shouldStartWithoutSelectedTeam() {

        LiveMyTeamDto result =
                service.getMyTeam();

        assertFalse(result.selected());

        assertFalse(result.available());

        assertNull(result.participantId());
    }

    @Test
    void shouldSelectExistingTeam() {

        LiveMyTeamDto result =
                service.selectTeam(

                        createRequest(
                                "29",
                                1L,
                                "race-1"
                        )
                );

        assertTrue(result.selected());

        assertTrue(result.available());

        assertEquals(
                "29",
                result.participantId()
        );

        assertEquals(
                13,
                result.kartNumber()
        );
    }

    @Test
    void shouldPreserveSelectionAfterKartChange() {

        selectDefaultTeam();

        configureSnapshot(

                1L,

                "race-1",

                createParticipant(
                        "29",
                        21,
                        4
                )
        );

        LiveMyTeamDto result =
                service.getMyTeam();

        assertTrue(result.selected());

        assertEquals(
                "29",
                result.participantId()
        );

        assertEquals(
                21,
                result.kartNumber()
        );
    }

    @Test
    void shouldUpdatePosition() {

        selectDefaultTeam();

        configureSnapshot(

                1L,

                "race-1",

                createParticipant(
                        "29",
                        13,
                        7
                )
        );

        assertEquals(

                7,

                service.getMyTeam().position()
        );
    }

    @Test
    void shouldRejectUnknownParticipant() {

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.selectTeam(

                                createRequest(
                                        "999",
                                        1L,
                                        "race-1"
                                )
                        )
                );

        assertEquals(

                HttpStatus.NOT_FOUND,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectOlderConnectionSelection() {

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.selectTeam(

                                createRequest(
                                        "29",
                                        0L,
                                        "race-1"
                                )
                        )
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectOlderSessionSelection() {

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.selectTeam(

                                createRequest(
                                        "29",
                                        1L,
                                        "old-race"
                                )
                        )
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldClearSelectionAfterConnectionChange() {

        selectDefaultTeam();

        configureSnapshot(

                2L,

                "race-1",

                createParticipant(
                        "29",
                        13,
                        1
                )
        );

        assertFalse(

                service.getMyTeam().selected()
        );
    }

    @Test
    void shouldClearSelectionAfterSessionChange() {

        selectDefaultTeam();

        configureSnapshot(

                1L,

                "race-2",

                createParticipant(
                        "29",
                        13,
                        1
                )
        );

        assertFalse(

                service.getMyTeam().selected()
        );
    }

    @Test
    void shouldPreserveTemporarilyMissingTeam() {

        selectDefaultTeam();

        configureSnapshot(
                1L,
                "race-1"
        );

        LiveMyTeamDto result =
                service.getMyTeam();

        assertTrue(result.selected());

        assertFalse(result.available());

        assertEquals(
                "29",
                result.participantId()
        );

        assertNull(result.kartNumber());
    }

    @Test
    void shouldRestoreTeamWhenItReappears() {

        selectDefaultTeam();

        configureSnapshot(
                1L,
                "race-1"
        );

        assertFalse(

                service.getMyTeam().available()
        );

        configureSnapshot(

                1L,

                "race-1",

                createParticipant(
                        "29",
                        21,
                        5
                )
        );

        LiveMyTeamDto result =
                service.getMyTeam();

        assertTrue(result.selected());

        assertTrue(result.available());

        assertEquals(
                21,
                result.kartNumber()
        );
    }

    @Test
    void shouldClearTeamManually() {

        selectDefaultTeam();

        LiveMyTeamDto result =
                service.clearSelection();

        assertFalse(result.selected());

        assertFalse(result.available());

        assertNull(result.participantId());
    }

    @Test
    void shouldRejectSelectionWithoutLiveData() {

        when(
                participantService.getParticipantSnapshot()
        ).thenReturn(

                new LiveParticipantSnapshot(

                        1L,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.CONNECTED,

                        null,

                        null,

                        null,

                        false,

                        List.of()
                )
        );

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.selectTeam(

                                createRequest(
                                        "29",
                                        1L,
                                        "race-1"
                                )
                        )
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldClearSelectionAfterDisconnection() {

        selectDefaultTeam();

        when(
                participantService.getParticipantSnapshot()
        ).thenReturn(

                new LiveParticipantSnapshot(

                        2L,

                        TimingProviderType.SIMULATION,

                        ConnectionStatus.DISCONNECTED,

                        null,

                        null,

                        null,

                        false,

                        List.of()
                )
        );

        assertFalse(

                service.getMyTeam().selected()
        );
    }
}