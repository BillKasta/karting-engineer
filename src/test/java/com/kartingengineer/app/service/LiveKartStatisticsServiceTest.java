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

class LiveKartStatisticsServiceTest {

    private LiveLapHistoryService lapHistoryService;

    private LivePitService pitService;

    private LiveKartStatisticsService service;

    private static final Instant PIT_ENTRY =
            Instant.parse("2026-12-09T12:30:00Z");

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

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(createCurrentStop())
                );

        when(lapHistoryService.getAllLaps())

                .thenReturn(List.of());
    }

    private LivePitStop createCurrentStop() {

        return createStop(

                1L,

                "29",

                13,

                21,

                24,

                PIT_ENTRY,

                false
        );
    }

    private LivePitStop createStop(

            long id,

            String participantId,

            int incomingKart,

            int outgoingKart,

            int lapNumber,

            Instant entry,

            boolean completed) {

        return new LivePitStop(

                id,

                1L,

                "race-1",

                participantId,

                "Team " + participantId,

                1,

                incomingKart,

                outgoingKart,

                lapNumber,

                entry,

                null,

                completed
                        ? entry.plusSeconds(120)
                        : null,

                completed
                        ? 125000L
                        : null
        );
    }

    private LiveLap createLap(

            String participantId,

            int kartNumber,

            int lapNumber,

            long lapTimeMillis,

            Instant receivedAt) {

        return new LiveLap(

                1L,

                TimingProviderType.PIXELCOM,

                "race-1",

                participantId,

                kartNumber,

                lapNumber,

                lapTimeMillis,

                null,

                receivedAt,

                null
        );
    }

    private LiveLap createLap(

            int lapNumber,

            long lapTimeMillis) {

        return createLap(

                "29",

                13,

                lapNumber,

                lapTimeMillis,

                PIT_ENTRY.minusSeconds(10)
        );
    }

    private void configureLaps(
            LiveLap... laps) {

        when(lapHistoryService.getAllLaps())

                .thenReturn(
                        List.of(laps)
                );
    }

    @Test
    void shouldCalculateBestLap() {

        configureLaps(

                createLap(21, 53142L),

                createLap(22, 52781L),

                createLap(23, 53021L),

                createLap(24, 52845L)
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                52781L,
                stint.bestLapMillis()
        );

        assertEquals(
                4,
                stint.recordedLaps()
        );
    }

    @Test
    void shouldCalculateAverageLap() {

        configureLaps(

                createLap(21, 53142L),

                createLap(22, 52781L),

                createLap(23, 53021L),

                createLap(24, 52845L)
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(

                52947.25,

                stint.averageLapMillis(),

                0.001
        );
    }

    @Test
    void shouldReturnUnknownStatisticsWithoutLaps() {

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                0,
                stint.recordedLaps()
        );

        assertNull(
                stint.bestLapMillis()
        );

        assertNull(
                stint.averageLapMillis()
        );
    }

    @Test
    void shouldExcludeOtherParticipants() {

        configureLaps(

                createLap(21, 53000L),

                createLap(

                        "30",

                        13,

                        22,

                        49000L,

                        PIT_ENTRY.minusSeconds(60)
                )
        );

        LiveKartStint stint =
                service.getLastStint(13)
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
    void shouldExcludeOtherKarts() {

        configureLaps(

                createLap(21, 53000L),

                createLap(

                        "29",

                        17,

                        22,

                        49000L,

                        PIT_ENTRY.minusSeconds(60)
                )
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                1,
                stint.recordedLaps()
        );
    }

    @Test
    void shouldExcludeLapsAfterPitEntry() {

        configureLaps(

                createLap(24, 53000L),

                createLap(

                        "29",

                        13,

                        25,

                        125000L,

                        PIT_ENTRY.plusSeconds(120)
                )
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                1,
                stint.recordedLaps()
        );

        assertEquals(
                53000.0,
                stint.averageLapMillis(),
                0.001
        );
    }

    @Test
    void shouldExcludePreviousPitLap() {

        LivePitStop previousStop =
                createStop(

                        1L,

                        "29",

                        17,

                        13,

                        10,

                        PIT_ENTRY.minusSeconds(900),

                        true
                );

        LivePitStop currentStop =
                createStop(

                        2L,

                        "29",

                        13,

                        21,

                        24,

                        PIT_ENTRY,

                        false
                );

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(
                                previousStop,
                                currentStop
                        )
                );

        configureLaps(

                createLap(11, 125000L),

                createLap(12, 53000L),

                createLap(13, 54000L)
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                2,
                stint.recordedLaps()
        );

        assertEquals(
                53500.0,
                stint.averageLapMillis(),
                0.001
        );

        assertEquals(
                12,
                stint.firstRecordedLapNumber()
        );
    }

    @Test
    void shouldExcludeOlderStintWithSameKart() {

        LivePitStop previousStop =
                createStop(

                        1L,

                        "29",

                        17,

                        13,

                        10,

                        PIT_ENTRY.minusSeconds(900),

                        true
                );

        LivePitStop currentStop =
                createStop(

                        2L,

                        "29",

                        13,

                        21,

                        24,

                        PIT_ENTRY,

                        false
                );

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(
                                previousStop,
                                currentStop
                        )
                );

        configureLaps(

                createLap(5, 49000L),

                createLap(12, 53000L),

                createLap(13, 54000L)
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                2,
                stint.recordedLaps()
        );

        assertEquals(
                53000L,
                stint.bestLapMillis()
        );
    }

    @Test
    void shouldReturnEmptyForUnusedKart() {

        assertTrue(

                service.getLastStint(99)
                        .isEmpty()
        );

        assertTrue(

                service.getKartStintHistory(99)
                        .isEmpty()
        );
    }

    @Test
    void shouldPreserveKartHistory() {

        LivePitStop firstStop =
                createStop(

                        1L,

                        "29",

                        13,

                        21,

                        24,

                        PIT_ENTRY,

                        true
                );

        LivePitStop secondStop =
                createStop(

                        2L,

                        "30",

                        13,

                        22,

                        40,

                        PIT_ENTRY.plusSeconds(1800),

                        false
                );

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(
                                firstStop,
                                secondStop
                        )
                );

        configureLaps(

                createLap(24, 53000L),

                createLap(

                        "30",

                        13,

                        40,

                        52000L,

                        PIT_ENTRY.plusSeconds(1700)
                )
        );

        List<LiveKartStint> history =
                service.getKartStintHistory(13);

        assertEquals(
                2,
                history.size()
        );

        assertEquals(
                53000L,
                history.get(0).bestLapMillis()
        );

        assertEquals(
                52000L,
                history.get(1).bestLapMillis()
        );
    }

    @Test
    void shouldEnrichPitLaneWithStatistics() {

        configureLaps(

                createLap(21, 53000L),

                createLap(22, 54000L)
        );

        when(pitService.getPitState())

                .thenReturn(

                        new LivePitStateDto(

                                true,

                                true,

                                1L,

                                "race-1",

                                List.of(

                                        new LivePitLaneDto(

                                                1,

                                                List.of(

                                                        new LivePitKartDto(
                                                                13,
                                                                null,
                                                                null,
                                                                0
                                                        ),

                                                        new LivePitKartDto(
                                                                22,
                                                                null,
                                                                null,
                                                                0
                                                        )
                                                )
                                        )
                                ),

                                List.of(),

                                0
                        )
                );

        LivePitStateDto state =
                service.getPitStateWithStatistics();

        LivePitKartDto kart =
                state.pitLanes()
                        .get(0)
                        .karts()
                        .get(0);

        assertEquals(
                13,
                kart.kartNumber()
        );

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

        assertNull(

                state.pitLanes()
                        .get(0)
                        .karts()
                        .get(1)
                        .bestLapMillis()
        );
    }

    @Test
    void shouldPreservePitLaneOrder() {

        when(pitService.getPitState())

                .thenReturn(

                        new LivePitStateDto(

                                true,

                                true,

                                1L,

                                "race-1",

                                List.of(

                                        new LivePitLaneDto(

                                                1,

                                                List.of(

                                                        new LivePitKartDto(
                                                                22,
                                                                null,
                                                                null,
                                                                0
                                                        ),

                                                        new LivePitKartDto(
                                                                23,
                                                                null,
                                                                null,
                                                                0
                                                        ),

                                                        new LivePitKartDto(
                                                                13,
                                                                null,
                                                                null,
                                                                0
                                                        )
                                                )
                                        )
                                ),

                                List.of(),

                                0
                        )
                );

        List<Integer> kartNumbers =
                service.getPitStateWithStatistics()

                        .pitLanes()

                        .get(0)

                        .karts()

                        .stream()

                        .map(LivePitKartDto::kartNumber)

                        .toList();

        assertEquals(

                List.of(22, 23, 13),

                kartNumbers
        );
    }

    @Test
    void shouldExcludeLapsFromAnotherConnection() {

        LiveLap oldLap =
                new LiveLap(

                        0L,

                        TimingProviderType.PIXELCOM,

                        "race-1",

                        "29",

                        13,

                        21,

                        49000L,

                        null,

                        PIT_ENTRY.minusSeconds(10),

                        null
                );

        configureLaps(

                oldLap,

                createLap(22, 53000L)
        );

        LiveKartStint stint =
                service.getLastStint(13)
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
    void shouldAvoidStatisticsForAmbiguousStint() {

        LivePitStop previousStop =
                createStop(

                        1L,

                        "29",

                        17,

                        13,

                        10,

                        PIT_ENTRY.minusSeconds(900),

                        false
                );

        LivePitStop currentStop =
                createStop(

                        2L,

                        "29",

                        13,

                        21,

                        24,

                        PIT_ENTRY,

                        false
                );

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(
                                previousStop,
                                currentStop
                        )
                );

        configureLaps(

                createLap(12, 53000L),

                createLap(13, 54000L)
        );

        LiveKartStint stint =
                service.getLastStint(13)
                        .orElseThrow();

        assertEquals(
                0,
                stint.recordedLaps()
        );

        assertNull(
                stint.bestLapMillis()
        );

        assertNull(
                stint.averageLapMillis()
        );
    }
}