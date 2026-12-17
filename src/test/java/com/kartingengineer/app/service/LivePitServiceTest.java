package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LivePitServiceTest {

    private LiveRaceConfigurationService configurationService;

    private LiveConnectionService connectionService;

    private LivePitService service;

    private LiveRaceConfiguration configuration;

    @BeforeEach
    void setUp() {

        configurationService =
                mock(LiveRaceConfigurationService.class);

        connectionService =
                mock(LiveConnectionService.class);

        service = new LivePitService(

                configurationService,

                connectionService
        );

        configuration =
                new LiveRaceConfiguration(

                        2,

                        15,

                        30,

                        120,

                        5,

                        List.of(

                                List.of(21, 22, 23),

                                List.of(24, 25, 26)
                        )
                );

        configureRace(1L);

        configureConnection(

                1L,

                ConnectionStatus.CONNECTED,

                Instant.now(),

                createEntry("29", 13),

                createEntry("30", 17)
        );
    }

    private void configureRace(long generation) {

        when(configurationService.getConfiguration())

                .thenReturn(

                        new LiveRaceConfigurationDto(

                                true,

                                generation,

                                TimingProviderType.PIXELCOM,

                                "race-1",

                                "Endurance Race",

                                configuration
                        )
                );
    }

    private LiveTimingEntry createEntry(

            String participantId,

            Integer kartNumber) {

        return new LiveTimingEntry(

                participantId,

                "Team " + participantId,

                null,

                1,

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

    private void configureConnection(

            long generation,

            ConnectionStatus status,

            Instant receivedAt,

            LiveTimingEntry... entries) {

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

                        receivedAt,

                        List.of(entries)
                );

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(

                        OperatingMode.LIVE,

                        TimingProviderType.PIXELCOM,

                        status,

                        receivedAt,

                        receivedAt,

                        "Test connection"
                );

        when(connectionService.getConnectionState())

                .thenReturn(

                        new LiveConnectionService
                                .LiveConnectionState(

                                generation,

                                info,

                                snapshot
                        )
                );
    }

    private LivePitStopRequest createRequest(

            String participantId,

            int laneNumber,

            int kartNumber) {

        return new LivePitStopRequest(

                1L,

                "race-1",

                "Endurance Race",

                participantId,

                laneNumber,

                kartNumber,

                20
        );
    }

    private List<Integer> getLaneKarts(int laneNumber) {

        return service.getPitState()

                .pitLanes()

                .get(laneNumber - 1)

                .karts()

                .stream()

                .map(LivePitKartDto::kartNumber)

                .toList();
    }

    @Test
    void shouldInitializePitLanes() {

        assertEquals(

                List.of(21, 22, 23),

                getLaneKarts(1)
        );

        assertEquals(

                List.of(24, 25, 26),

                getLaneKarts(2)
        );
    }

    @Test
    void shouldPerformFifoKartSwap() {

        LivePitStop stop =
                service.performPitStop(

                        createRequest("29", 1, 13)
                );

        assertEquals(
                13,
                stop.incomingKartNumber()
        );

        assertEquals(
                21,
                stop.outgoingKartNumber()
        );

        assertEquals(

                List.of(22, 23, 13),

                getLaneKarts(1)
        );
    }

    @Test
    void shouldPreserveOtherPitLane() {

        service.performPitStop(

                createRequest("29", 1, 13)
        );

        assertEquals(

                List.of(24, 25, 26),

                getLaneKarts(2)
        );
    }

    @Test
    void shouldSupportDifferentParticipants() {

        service.performPitStop(

                createRequest("29", 1, 13)
        );

        LivePitStop second =
                service.performPitStop(

                        createRequest("30", 1, 17)
                );

        assertEquals(

                22,

                second.outgoingKartNumber()
        );

        assertEquals(

                List.of(23, 13, 17),

                getLaneKarts(1)
        );
    }

    @Test
    void shouldRejectDuplicatePitStop() {

        service.performPitStop(

                createRequest("29", 1, 13)
        );

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(

                        createRequest("29", 1, 13)
                )
        );

        assertEquals(

                1,

                service.getPitStopHistory().size()
        );
    }

    @Test
    void shouldRejectInvalidLane() {

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(

                        createRequest("29", 3, 13)
                )
        );
    }

    @Test
    void shouldRejectUnknownParticipant() {

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(

                        createRequest("999", 1, 13)
                )
        );
    }

    @Test
    void shouldRejectChangedKartNumber() {

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(

                        createRequest("29", 1, 99)
                )
        );
    }

    @Test
    void shouldRejectOldLapCount() {

        LivePitStopRequest request =
                new LivePitStopRequest(

                        1L,

                        "race-1",

                        "Endurance Race",

                        "29",

                        1,

                        13,

                        19
                );

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(request)
        );
    }

    @Test
    void shouldRejectDisconnectedProvider() {

        configureConnection(

                1L,

                ConnectionStatus.DISCONNECTED,

                Instant.now(),

                createEntry("29", 13)
        );

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(

                        createRequest("29", 1, 13)
                )
        );
    }

    @Test
    void shouldAllowPitAfter30SecondsWithoutNewRaceData() {

        configureConnection(
                1L,
                ConnectionStatus.CONNECTED,
                Instant.now().minusSeconds(30),
                createEntry("29", 13)
        );

        LivePitStop stop = service.performPitStop(
                createRequest("29", 1, 13)
        );

        assertNotNull(stop);

        assertFalse(stop.isCompleted());

        assertEquals(
                13,
                stop.incomingKartNumber()
        );

        assertEquals(
                21,
                stop.outgoingKartNumber()
        );

        assertEquals(
                stop,
                service.getActivePitStop("29")
        );

        assertEquals(
                List.of(22, 23, 13),
                getLaneKarts(1)
        );

        assertTrue(
                service.getPitState().dataAvailable()
        );
    }

    @Test
    void shouldAllowPitAfter120SecondsWithoutNewRaceData() {

        configureConnection(
                1L,
                ConnectionStatus.CONNECTED,
                Instant.now().minusSeconds(120),
                createEntry("29", 13)
        );

        LivePitStop stop = service.performPitStop(
                createRequest("29", 1, 13)
        );

        assertNotNull(stop);

        assertFalse(stop.isCompleted());

        assertEquals(
                stop,
                service.getActivePitStop("29")
        );

        assertEquals(
                1,
                service.getPitStopHistory().size()
        );

        assertEquals(
                List.of(22, 23, 13),
                getLaneKarts(1)
        );
    }

    @Test
    void shouldRejectPitWhileConnectionIsStale() {

        configureConnection(
                1L,
                ConnectionStatus.STALE,
                Instant.now().minusSeconds(1),
                createEntry("29", 13)
        );

        assertThrows(
                ResponseStatusException.class,
                () -> service.performPitStop(
                        createRequest("29", 1, 13)
                )
        );

        assertTrue(
                service.getPitStopHistory().isEmpty()
        );

        assertEquals(
                List.of(21, 22, 23),
                getLaneKarts(1)
        );

        assertFalse(
                service.getPitState().dataAvailable()
        );
    }

    @Test
    void shouldRejectPitWhileProviderIsReconnecting() {

        configureConnection(
                1L,
                ConnectionStatus.RECONNECTING,
                Instant.now().minusSeconds(1),
                createEntry("29", 13)
        );

        assertThrows(
                ResponseStatusException.class,
                () -> service.performPitStop(
                        createRequest("29", 1, 13)
                )
        );

        assertTrue(
                service.getPitStopHistory().isEmpty()
        );

        assertEquals(
                List.of(21, 22, 23),
                getLaneKarts(1)
        );

        assertFalse(
                service.getPitState().dataAvailable()
        );
    }

    @Test
    void shouldRejectOutgoingKartAlreadyAssigned() {

        configureConnection(

                1L,

                ConnectionStatus.CONNECTED,

                Instant.now(),

                createEntry("29", 13),

                createEntry("30", 21)
        );

        assertThrows(

                ResponseStatusException.class,

                () -> service.performPitStop(

                        createRequest("29", 1, 13)
                )
        );
    }

    @Test
    void shouldRecordActivePitStop() {

        LivePitStop stop =
                service.performPitStop(

                        createRequest("29", 1, 13)
                );

        assertEquals(

                stop,

                service.getActivePitStop("29")
        );

        assertFalse(
                stop.isCompleted()
        );

        assertEquals(

                0,

                service.getPitState()
                        .completedPitStops()
        );
    }

    @Test
    void shouldResetAfterConnectionChange() {

        service.performPitStop(

                createRequest("29", 1, 13)
        );

        configureRace(2L);

        configureConnection(

                2L,

                ConnectionStatus.CONNECTED,

                Instant.now(),

                createEntry("29", 13)
        );

        assertTrue(

                service.getPitStopHistory()
                        .isEmpty()
        );

        assertEquals(

                List.of(21, 22, 23),

                getLaneKarts(1)
        );
    }

    @Test
    void shouldPreserveHistoryDuringTemporaryDataLoss() {

        service.performPitStop(

                createRequest("29", 1, 13)
        );

        configureConnection(

                1L,

                ConnectionStatus.STALE,

                Instant.now(),

                createEntry("29", 13)
        );

        assertEquals(

                1,

                service.getPitStopHistory().size()
        );

        assertEquals(

                List.of(22, 23, 13),

                getLaneKarts(1)
        );

        assertFalse(

                service.getPitState().dataAvailable()
        );
    }
}