package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LivePitCompletionTest {

    private LiveConnectionService connectionService;

    private LiveRaceConfigurationService configurationService;

    private LivePitService service;

    private LivePitStop declaredStop;

    @BeforeEach
    void setUp() {

        connectionService =
                mock(LiveConnectionService.class);

        configurationService =
                mock(LiveRaceConfigurationService.class);

        service = new LivePitService(
                configurationService,
                connectionService
        );

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(

                        1,
                        15,
                        30,
                        120,
                        5,

                        List.of(
                                List.of(21, 22, 23)
                        )
                );

        when(configurationService.getConfiguration())

                .thenReturn(

                        new LiveRaceConfigurationDto(

                                true,

                                1L,

                                TimingProviderType.PIXELCOM,

                                "race-1",

                                "Endurance Race",

                                configuration
                        )
                );

        publishSnapshot(

                13,

                20,

                53000L,

                null,

                Instant.now().minusMillis(100)
        );

        declaredStop = service.performPitStop(

                new LivePitStopRequest(

                        1L,

                        "race-1",

                        "Endurance Race",

                        "29",

                        1,

                        13,

                        20
                )
        );
    }

    private void publishSnapshot(
            int kartNumber,
            int totalLaps,
            Long lapTime,
            Boolean inPit,
            Instant receivedAt) {

        LiveTimingEntry entry =
                new LiveTimingEntry(

                        "29",

                        "Team Alpha",

                        null,

                        1,

                        kartNumber,

                        totalLaps,

                        lapTime,

                        52000L,

                        LiveTimingGap.unknown(),

                        LiveTimingGap.unknown(),

                        inPit,

                        null
                );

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

                        List.of(entry)
                );

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(

                        OperatingMode.LIVE,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.CONNECTED,

                        receivedAt,

                        receivedAt,

                        "Test connection"
                );

        when(connectionService.getConnectionState())

                .thenReturn(

                        new LiveConnectionService
                                .LiveConnectionState(

                                1L,

                                info,

                                snapshot
                        )
                );
    }

    private Instant nextTimestamp() {

        while (!Instant.now()
                .isAfter(declaredStop.entryTimestamp())) {

            Thread.onSpinWait();
        }

        return Instant.now();
    }

    @Test
    void shouldCompleteOnExpectedNextLap() {

        publishSnapshot(
                21,
                21,
                125000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        assertNull(
                service.getActivePitStop("29")
        );

        LivePitStop completed =
                service.getLastCompletedPitStop("29");

        assertNotNull(completed);

        assertTrue(completed.isCompleted());

        assertEquals(
                125000L,
                completed.pitLapTimeMillis()
        );
    }

    @Test
    void shouldNotCompleteWithoutNewLap() {

        publishSnapshot(
                21,
                20,
                53000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        assertNotNull(
                service.getActivePitStop("29")
        );
    }

    @Test
    void shouldNotCompleteWithWrongKart() {

        publishSnapshot(
                22,
                21,
                125000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        assertNotNull(
                service.getActivePitStop("29")
        );
    }

    // ==================================================
    // PIT STOP RECOVERY
    // ==================================================

    @Test
    void shouldRecoverPitAfterMissingLaps() {

        Instant recoveredAt =
                nextTimestamp();

        publishSnapshot(
                21,
                23,
                53000L,
                false,
                recoveredAt
        );

        service.updatePitStops();

        // The pit stop must no longer be active.

        assertNull(
                service.getActivePitStop("29")
        );

        LivePitStop recovered =
                service.getLastCompletedPitStop("29");

        assertNotNull(recovered);

        // The kart change has been recognized.

        assertTrue(recovered.isCompleted());

        assertTrue(recovered.isRecovered());

        // The actual pit lap time is unknown.

        assertNull(
                recovered.pitLapTimeMillis()
        );

        // Preserve the original pit stop identity.

        assertEquals(
                declaredStop.pitStopId(),
                recovered.pitStopId()
        );

        assertEquals(
                declaredStop.entryTimestamp(),
                recovered.entryTimestamp()
        );

        assertEquals(
                recoveredAt,
                recovered.completionTimestamp()
        );

        assertEquals(
                13,
                recovered.incomingKartNumber()
        );

        assertEquals(
                21,
                recovered.outgoingKartNumber()
        );

        // Repeated updates must not duplicate the stop.

        service.updatePitStops();

        service.updatePitStops();

        assertEquals(
                1,
                service.getPitStopHistory().size()
        );

        assertEquals(
                1,
                service.getPitState().completedPitStops()
        );

        // The pit lane must remain unchanged.

        List<Integer> karts =
                service.getPitState()
                        .pitLanes()
                        .get(0)
                        .karts()
                        .stream()
                        .map(LivePitKartDto::kartNumber)
                        .toList();

        assertEquals(
                List.of(22, 23, 13),
                karts
        );
    }

    @Test
    void shouldNotCompleteWithoutLapTime() {

        publishSnapshot(
                21,
                21,
                null,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        assertNotNull(
                service.getActivePitStop("29")
        );
    }

    @Test
    void shouldNotCompleteWhileStillInPit() {

        publishSnapshot(
                21,
                21,
                125000L,
                true,
                nextTimestamp()
        );

        service.updatePitStops();

        assertNotNull(
                service.getActivePitStop("29")
        );
    }

    @Test
    void shouldNotDuplicateCompletedPitStop() {

        publishSnapshot(
                21,
                21,
                125000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        service.updatePitStops();

        service.updatePitStops();

        assertEquals(
                1,
                service.getPitStopHistory().size()
        );

        assertEquals(
                1,
                service.getPitState().completedPitStops()
        );
    }

    @Test
    void shouldPreserveQueueAfterCompletion() {

        publishSnapshot(
                21,
                21,
                125000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        List<Integer> karts =
                service.getPitState()

                        .pitLanes()

                        .get(0)

                        .karts()

                        .stream()

                        .map(LivePitKartDto::kartNumber)

                        .toList();

        assertEquals(
                List.of(22, 23, 13),
                karts
        );
    }

    @Test
    void shouldAllowSecondPitStopAfterCompletion() {

        publishSnapshot(
                21,
                21,
                125000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        LivePitStop second =
                service.performPitStop(

                        new LivePitStopRequest(

                                1L,

                                "race-1",

                                "Endurance Race",

                                "29",

                                1,

                                21,

                                21
                        )
                );

        assertEquals(
                22,
                second.outgoingKartNumber()
        );

        assertEquals(
                2,
                service.getPitStopHistory().size()
        );
    }

    @Test
    void shouldRejectSnapshotBeforePitEntry() {

        publishSnapshot(
                21,
                21,
                125000L,
                false,
                declaredStop.entryTimestamp()
                        .minusMillis(100)
        );

        service.updatePitStops();

        assertNotNull(
                service.getActivePitStop("29")
        );
    }

    @Test
    void shouldRecordCompletedStopBelowMinimum() {

        publishSnapshot(
                21,
                21,
                110000L,
                false,
                nextTimestamp()
        );

        service.updatePitStops();

        LivePitStop completed =
                service.getLastCompletedPitStop("29");

        assertNotNull(completed);

        assertTrue(completed.isCompleted());

        assertEquals(
                110000L,
                completed.pitLapTimeMillis()
        );
    }
}