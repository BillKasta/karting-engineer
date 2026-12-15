package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LivePitKartDto;
import com.kartingengineer.app.dto.LivePitLaneDto;
import com.kartingengineer.app.dto.LivePitStateDto;

import com.kartingengineer.app.model.LiveKartStint;
import com.kartingengineer.app.model.LiveLap;
import com.kartingengineer.app.model.LivePitStop;

import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveKartRecoveryStatisticsTest {

    private static final Instant PIT_ENTRY =
            Instant.parse("2026-12-15T12:15:00Z");

    private static final Instant RECOVERY_TIME =
            PIT_ENTRY.plusSeconds(240);

    private static final Instant NEXT_PIT_ENTRY =
            RECOVERY_TIME.plusSeconds(600);

    private static final String SESSION_ID =
            "pixelcom-race-1";

    private LiveLapHistoryService lapHistoryService;

    private LivePitService pitService;

    private LiveKartStatisticsService service;

    private LivePitStop recoveredStop;

    private LivePitStop nextStop;

    @BeforeEach
    void setUp() {

        lapHistoryService =
                mock(LiveLapHistoryService.class);

        pitService =
                mock(LivePitService.class);

        service = new LiveKartStatisticsService(
                lapHistoryService,
                pitService
        );

        LivePitStop firstStop = createStop(
                1L,
                10,
                20,
                15,
                PIT_ENTRY
        );

        recoveredStop =
                firstStop.recover(RECOVERY_TIME);

        nextStop = createStop(
                2L,
                20,
                21,
                28,
                NEXT_PIT_ENTRY
        );

        when(pitService.getPitStopHistory())
                .thenReturn(
                        List.of(
                                recoveredStop,
                                nextStop
                        )
                );

        when(lapHistoryService.getAllLaps())
                .thenReturn(List.of());
    }

    private LivePitStop createStop(
            long id,
            int incomingKart,
            int outgoingKart,
            int lapNumber,
            Instant entryTime) {

        return new LivePitStop(
                id,
                1L,
                SESSION_ID,
                "team-1",
                "Team Fire",
                1,
                incomingKart,
                outgoingKart,
                lapNumber,
                entryTime,
                null,
                null,
                null
        );
    }

    private LiveLap createLap(
            int kartNumber,
            int lapNumber,
            long lapTime,
            Instant receivedAt) {

        return createLap(
                kartNumber,
                lapNumber,
                lapTime,
                receivedAt,
                null
        );
    }

    private LiveLap createLap(
            int kartNumber,
            int lapNumber,
            long lapTime,
            Instant receivedAt,
            Instant actualLapTimestamp) {

        return new LiveLap(
                1L,
                TimingProviderType.PIXELCOM,
                SESSION_ID,
                "team-1",
                kartNumber,
                lapNumber,
                lapTime,
                null,
                receivedAt,
                actualLapTimestamp
        );
    }

    private void configureLaps(LiveLap... laps) {

        when(lapHistoryService.getAllLaps())
                .thenReturn(
                        List.of(laps)
                );
    }

    // ==================================================
    // PREVIOUS KART STATISTICS
    // ==================================================

    @Test
    void shouldPreserveStatisticsOfIncomingKart() {

        configureLaps(

                createLap(
                        10,
                        13,
                        53000L,
                        PIT_ENTRY.minusSeconds(120)
                ),

                createLap(
                        10,
                        14,
                        52000L,
                        PIT_ENTRY.minusSeconds(60)
                ),

                createLap(
                        10,
                        15,
                        54000L,
                        PIT_ENTRY.minusSeconds(5)
                )
        );

        LiveKartStint stint =
                service.getLastStint(10)
                        .orElseThrow();

        assertEquals(
                3,
                stint.recordedLaps()
        );

        assertEquals(
                52000L,
                stint.bestLapMillis()
        );

        assertEquals(
                53000.0,
                stint.averageLapMillis(),
                0.001
        );
    }

    // ==================================================
    // RECOVERY BOUNDARY
    // ==================================================

    @Test
    void shouldExcludeLapReceivedBeforeRecovery() {

        configureLaps(

                createLap(
                        20,
                        17,
                        49000L,
                        RECOVERY_TIME.minusSeconds(60)
                ),

                createLap(
                        20,
                        19,
                        53000L,
                        RECOVERY_TIME.plusSeconds(60)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                1,
                stint.recordedLaps()
        );

        assertEquals(
                53000L,
                stint.bestLapMillis()
        );

        assertEquals(
                19,
                stint.firstRecordedLapNumber()
        );
    }

    @Test
    void shouldExcludeRecoverySnapshotLap() {

        configureLaps(

                createLap(
                        20,
                        18,
                        49000L,
                        RECOVERY_TIME
                ),

                createLap(
                        20,
                        19,
                        53000L,
                        RECOVERY_TIME.plusSeconds(60)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                1,
                stint.recordedLaps()
        );

        assertEquals(
                53000L,
                stint.bestLapMillis()
        );
    }

    @Test
    void shouldExcludeLateReceivedLapCompletedBeforeRecovery() {

        configureLaps(

                createLap(
                        20,
                        18,
                        49000L,
                        RECOVERY_TIME.plusSeconds(1),
                        RECOVERY_TIME.minusSeconds(10)
                ),

                createLap(
                        20,
                        19,
                        53000L,
                        RECOVERY_TIME.plusSeconds(60),
                        RECOVERY_TIME.plusSeconds(59)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                1,
                stint.recordedLaps()
        );

        assertEquals(
                53000L,
                stint.bestLapMillis()
        );

        assertEquals(
                19,
                stint.firstRecordedLapNumber()
        );
    }

    // ==================================================
    // STATISTICS AFTER RECOVERY
    // ==================================================

    @Test
    void shouldCalculateStatisticsFromPostRecoveryLaps() {

        configureLaps(

                createLap(
                        20,
                        19,
                        53200L,
                        RECOVERY_TIME.plusSeconds(60)
                ),

                createLap(
                        20,
                        20,
                        52900L,
                        RECOVERY_TIME.plusSeconds(120)
                ),

                createLap(
                        20,
                        21,
                        53500L,
                        RECOVERY_TIME.plusSeconds(180)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                3,
                stint.recordedLaps()
        );

        assertEquals(
                52900L,
                stint.bestLapMillis()
        );

        assertEquals(
                53200.0,
                stint.averageLapMillis(),
                0.001
        );

        assertEquals(
                19,
                stint.firstRecordedLapNumber()
        );

        assertEquals(
                21,
                stint.lastRecordedLapNumber()
        );
    }

    @Test
    void shouldNotInventMissingLapTimes() {

        configureLaps(

                createLap(
                        20,
                        19,
                        52000L,
                        RECOVERY_TIME.plusSeconds(60)
                ),

                createLap(
                        20,
                        24,
                        54000L,
                        RECOVERY_TIME.plusSeconds(360)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                2,
                stint.recordedLaps()
        );

        assertEquals(
                52000L,
                stint.bestLapMillis()
        );

        assertEquals(
                53000.0,
                stint.averageLapMillis(),
                0.001
        );

        assertEquals(
                19,
                stint.firstRecordedLapNumber()
        );

        assertEquals(
                24,
                stint.lastRecordedLapNumber()
        );
    }

    @Test
    void shouldReturnUnknownStatisticsWithoutPostRecoveryLaps() {

        configureLaps(

                createLap(
                        20,
                        17,
                        53000L,
                        RECOVERY_TIME.minusSeconds(60)
                ),

                createLap(
                        20,
                        18,
                        54000L,
                        RECOVERY_TIME
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                0,
                stint.recordedLaps()
        );

        assertNull(stint.bestLapMillis());

        assertNull(stint.averageLapMillis());

        assertNull(stint.firstRecordedLapNumber());

        assertNull(stint.lastRecordedLapNumber());
    }

    @Test
    void shouldExcludeNextPitLapAfterRecovery() {

        configureLaps(

                createLap(
                        20,
                        28,
                        53000L,
                        NEXT_PIT_ENTRY.minusSeconds(5)
                ),

                createLap(
                        20,
                        29,
                        125000L,
                        NEXT_PIT_ENTRY.plusSeconds(125)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                1,
                stint.recordedLaps()
        );

        assertEquals(
                53000L,
                stint.bestLapMillis()
        );

        assertEquals(
                53000.0,
                stint.averageLapMillis(),
                0.001
        );
    }

    // ==================================================
    // PIT LANE STATISTICS
    // ==================================================

    @Test
    void shouldPreserveStatisticsWhileDisconnected() {

        configureLaps(

                createLap(
                        20,
                        19,
                        53000L,
                        RECOVERY_TIME.plusSeconds(60)
                ),

                createLap(
                        20,
                        20,
                        54000L,
                        RECOVERY_TIME.plusSeconds(120)
                )
        );

        when(pitService.getPitState())
                .thenReturn(
                        new LivePitStateDto(
                                true,
                                false,
                                1L,
                                SESSION_ID,
                                List.of(
                                        new LivePitLaneDto(
                                                1,
                                                List.of(
                                                        new LivePitKartDto(
                                                                20,
                                                                null,
                                                                null,
                                                                0
                                                        )
                                                )
                                        )
                                ),
                                List.of(nextStop),
                                1
                        )
                );

        LivePitStateDto state =
                service.getPitStateWithStatistics();

        assertFalse(
                state.dataAvailable()
        );

        LivePitKartDto kart =
                state.pitLanes()
                        .get(0)
                        .karts()
                        .get(0);

        assertEquals(
                53000L,
                kart.bestLapMillis()
        );

        assertEquals(
                53500.0,
                kart.averageLapMillis(),
                0.001
        );

        assertEquals(
                2,
                kart.recordedLaps()
        );
    }

    // ==================================================
    // NORMAL PIT REGRESSION
    // ==================================================

    @Test
    void shouldPreserveNormalPitStatistics() {

        LivePitStop normalStop = createStop(
                1L,
                10,
                20,
                15,
                PIT_ENTRY
        ).complete(
                PIT_ENTRY.plusSeconds(125),
                125000L
        );

        when(pitService.getPitStopHistory())
                .thenReturn(
                        List.of(
                                normalStop,
                                nextStop
                        )
                );

        configureLaps(

                createLap(
                        20,
                        16,
                        125000L,
                        PIT_ENTRY.plusSeconds(125)
                ),

                createLap(
                        20,
                        17,
                        52000L,
                        PIT_ENTRY.plusSeconds(180)
                ),

                createLap(
                        20,
                        18,
                        54000L,
                        PIT_ENTRY.plusSeconds(240)
                )
        );

        LiveKartStint stint =
                service.getLastStint(20)
                        .orElseThrow();

        assertEquals(
                2,
                stint.recordedLaps()
        );

        assertEquals(
                52000L,
                stint.bestLapMillis()
        );

        assertEquals(
                53000.0,
                stint.averageLapMillis(),
                0.001
        );
    }
}