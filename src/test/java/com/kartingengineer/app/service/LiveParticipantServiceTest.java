package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveParticipantServiceTest {

    private LiveConnectionService liveConnectionService;

    private LiveParticipantService participantService;

    @BeforeEach
    void setUp() {

        liveConnectionService =
                mock(LiveConnectionService.class);

        participantService =
                new LiveParticipantService(
                        liveConnectionService
                );
    }

    private LiveTimingEntry createEntry(
            String participantId,
            String teamName,
            Integer position,
            Integer kartNumber) {

        return new LiveTimingEntry(

                participantId,

                teamName,

                null,

                position,

                kartNumber,

                20,

                53000L,

                52000L,

                LiveTimingGap.unknown(),

                LiveTimingGap.unknown(),

                null,

                null
        );
    }

    private void configureState(
            long generation,
            ConnectionStatus status,
            List<LiveTimingEntry> entries) {

        Instant now = Instant.now();

        LiveRaceSnapshot snapshot =
                new LiveRaceSnapshot(

                        TimingProviderType.PIXELCOM,

                        "race-1",

                        "Endurance Race",

                        LiveSessionType.ENDURANCE,

                        LiveSessionStatus.RUNNING,

                        7200000L,

                        1200000L,

                        6000000L,

                        null,

                        now,

                        entries
                );

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(

                        OperatingMode.LIVE,

                        TimingProviderType.PIXELCOM,

                        status,

                        now,

                        now,

                        "Test connection"
                );

        when(
                liveConnectionService.getConnectionState()
        ).thenReturn(

                new LiveConnectionService.LiveConnectionState(

                        generation,

                        info,

                        snapshot
                )
        );
    }

    @Test
    void shouldReturnParticipants() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(

                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        ),

                        createEntry(
                                "30",
                                "Team Beta",
                                2,
                                17
                        )
                )
        );

        LiveParticipantSnapshot snapshot =
                participantService.getParticipantSnapshot();

        assertTrue(snapshot.dataAvailable());

        assertEquals(
                2,
                snapshot.participantCount()
        );

        assertEquals(
                "race-1",
                snapshot.sessionId()
        );
    }

    @Test
    void shouldPreserveProviderRanking() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(

                        createEntry(
                                "30",
                                "Team Beta",
                                2,
                                17
                        ),

                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        List<LiveParticipantDto> participants =
                participantService.getParticipants();

        assertEquals(
                "29",
                participants.get(0).participantId()
        );

        assertEquals(
                "30",
                participants.get(1).participantId()
        );
    }

    @Test
    void shouldFindParticipantById() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(

                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        LiveParticipantDto participant =
                participantService

                        .getParticipant("29")

                        .orElseThrow();

        assertEquals(
                "Team Alpha",
                participant.teamName()
        );

        assertEquals(
                13,
                participant.kartNumber()
        );
    }

    @Test
    void shouldPreserveIdentityAfterKartChange() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(
                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        LiveParticipantDto before =
                participantService

                        .getParticipant("29")

                        .orElseThrow();

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(
                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                21
                        )
                )
        );

        LiveParticipantDto after =
                participantService

                        .getParticipant("29")

                        .orElseThrow();

        assertEquals(

                before.participantId(),

                after.participantId()
        );

        assertNotEquals(

                before.kartNumber(),

                after.kartNumber()
        );

        assertEquals(
                21,
                after.kartNumber()
        );
    }

    @Test
    void shouldReturnEmptyWhenParticipantDoesNotExist() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(
                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        assertTrue(

                participantService

                        .getParticipant("999")

                        .isEmpty()
        );
    }

    @Test
    void shouldNotExposeParticipantsAfterDisconnection() {

        configureState(

                1L,

                ConnectionStatus.DISCONNECTED,

                List.of(
                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        LiveParticipantSnapshot snapshot =
                participantService.getParticipantSnapshot();

        assertFalse(
                snapshot.dataAvailable()
        );

        assertTrue(
                snapshot.participants().isEmpty()
        );
    }

    @Test
    void shouldPreserveUnknownPitStatus() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(
                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        LiveParticipantDto participant =
                participantService

                        .getParticipant("29")

                        .orElseThrow();

        assertNull(
                participant.inPit()
        );
    }

    @Test
    void shouldPreserveConnectionGeneration() {

        configureState(

                5L,

                ConnectionStatus.CONNECTED,

                List.of()
        );

        LiveParticipantSnapshot snapshot =
                participantService.getParticipantSnapshot();

        assertEquals(
                5L,
                snapshot.connectionGeneration()
        );
    }

    @Test
    void shouldHandleMissingRaceSnapshot() {

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(

                        OperatingMode.LIVE,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.CONNECTED,

                        Instant.now(),

                        null,

                        "Waiting for race data"
                );

        when(
                liveConnectionService.getConnectionState()
        ).thenReturn(

                new LiveConnectionService.LiveConnectionState(

                        1L,

                        info,

                        null
                )
        );

        LiveParticipantSnapshot snapshot =
                participantService.getParticipantSnapshot();

        assertFalse(
                snapshot.dataAvailable()
        );

        assertEquals(
                0,
                snapshot.participantCount()
        );
    }

    @Test
    void shouldNotMixParticipantsFromDifferentConnections() {

        configureState(

                1L,

                ConnectionStatus.CONNECTED,

                List.of(
                        createEntry(
                                "29",
                                "Team Alpha",
                                1,
                                13
                        )
                )
        );

        assertTrue(

                participantService

                        .getParticipant("29")

                        .isPresent()
        );

        configureState(

                2L,

                ConnectionStatus.CONNECTED,

                List.of(
                        createEntry(
                                "50",
                                "Team Gamma",
                                1,
                                8
                        )
                )
        );

        assertTrue(

                participantService

                        .getParticipant("29")

                        .isEmpty()
        );

        assertTrue(

                participantService

                        .getParticipant("50")

                        .isPresent()
        );
    }
}