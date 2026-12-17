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

class LivePitRecoveryKartStatisticsTest {

    private static final long GENERATION = 2L;
    private static final String SESSION_ID = "race-1";
    private static final String PARTICIPANT_ID = "team-1";

    private static final Instant FIRST_ENTRY =
            Instant.parse("2026-12-17T12:00:00Z");

    private static final Instant RECOVERY_TIME =
            FIRST_ENTRY.plusSeconds(240);

    private static final Instant SECOND_ENTRY =
            FIRST_ENTRY.plusSeconds(600);

    private LiveLapHistoryService lapHistoryService;
    private LivePitService pitService;
    private LiveKartStatisticsService statisticsService;

    private LivePitStop recoveredStop;
    private LivePitStop nextStop;

    @BeforeEach
    void setUp() {

        lapHistoryService = mock(LiveLapHistoryService.class);
        pitService = mock(LivePitService.class);

        statisticsService = new LiveKartStatisticsService(
                lapHistoryService,
                pitService
        );

        recoveredStop = new LivePitStop(
                1L, GENERATION, SESSION_ID, PARTICIPANT_ID,
                "Team Fire", 1, 10, 20, 15, FIRST_ENTRY,
                null, null, null
        ).recover(RECOVERY_TIME);

        nextStop = new LivePitStop(
                2L, GENERATION, SESSION_ID, PARTICIPANT_ID,
                "Team Fire", 1, 20, 21, 21, SECOND_ENTRY,
                null, null, null
        );

        when(pitService.getPitStopHistory())
                .thenReturn(List.of(recoveredStop, nextStop));

        when(lapHistoryService.getAllLaps())
                .thenReturn(List.of());
    }

    private LiveLap lap(
            int providerKart,
            int number,
            long millis,
            Instant receivedAt) {

        return new LiveLap(
                GENERATION,
                TimingProviderType.PIXELCOM,
                SESSION_ID,
                PARTICIPANT_ID,
                providerKart,
                number,
                millis,
                null,
                receivedAt,
                null
        );
    }

    private void publishLaps(LiveLap... laps) {

        when(lapHistoryService.getAllLaps())
                .thenReturn(List.of(laps));
    }

    @Test
    void shouldPreserveIncomingKartStatisticsAfterRecovery() {

        publishLaps(
                lap(10, 14, 53000L, FIRST_ENTRY.minusSeconds(60)),
                lap(10, 15, 52000L, FIRST_ENTRY.minusSeconds(10)),
                lap(10, 16, 125000L, FIRST_ENTRY.plusSeconds(120)),
                lap(10, 19, 49000L, RECOVERY_TIME.plusSeconds(55))
        );

        LiveKartStint stint =
                statisticsService.getLastStint(10).orElseThrow();

        assertEquals(2, stint.recordedLaps());
        assertEquals(52000L, stint.bestLapMillis());
        assertEquals(52500.0, stint.averageLapMillis(), 0.001);
        assertEquals(14, stint.firstRecordedLapNumber());
        assertEquals(15, stint.lastRecordedLapNumber());
    }

    @Test
    void shouldExcludeUncertainLapsUntilRecovery() {

        publishLaps(
                lap(10, 16, 125000L, FIRST_ENTRY.plusSeconds(120)),
                lap(10, 17, 47000L, RECOVERY_TIME.minusSeconds(30)),
                lap(10, 18, 48000L, RECOVERY_TIME),
                lap(10, 19, 53000L, RECOVERY_TIME.plusSeconds(55)),
                lap(10, 20, 54000L, RECOVERY_TIME.plusSeconds(110))
        );

        LiveKartStint stint =
                statisticsService.getLastStint(20).orElseThrow();

        assertEquals(2, stint.recordedLaps());
        assertEquals(53000L, stint.bestLapMillis());
        assertEquals(53500.0, stint.averageLapMillis(), 0.001);
        assertEquals(19, stint.firstRecordedLapNumber());
        assertEquals(20, stint.lastRecordedLapNumber());
    }

    @Test
    void shouldUseManualKartAssignmentAfterRecovery() {

        publishLaps(
                lap(10, 19, 52000L, RECOVERY_TIME.plusSeconds(55)),
                lap(10, 20, 54000L, RECOVERY_TIME.plusSeconds(110)),
                lap(10, 21, 53000L, SECOND_ENTRY.minusSeconds(10))
        );

        LiveKartStint stint =
                statisticsService.getLastStint(20).orElseThrow();

        assertEquals(3, stint.recordedLaps());
        assertEquals(52000L, stint.bestLapMillis());
        assertEquals(53000.0, stint.averageLapMillis(), 0.001);
        assertEquals(0, statisticsService.getLastStint(10)
                .orElseThrow().recordedLaps());
    }

    @Test
    void shouldExcludeDelayedLapWithTimestampBeforeRecovery() {

        LiveLap delayedLap = mock(LiveLap.class);

        when(delayedLap.connectionGeneration()).thenReturn(GENERATION);
        when(delayedLap.sessionId()).thenReturn(SESSION_ID);
        when(delayedLap.participantId()).thenReturn(PARTICIPANT_ID);
        when(delayedLap.lapNumber()).thenReturn(17);
        when(delayedLap.receivedAt())
                .thenReturn(RECOVERY_TIME.plusSeconds(1));
        when(delayedLap.lastLapTimestamp())
                .thenReturn(RECOVERY_TIME.minusSeconds(30));

        publishLaps(
                delayedLap,
                lap(10, 19, 53000L, RECOVERY_TIME.plusSeconds(55))
        );

        LiveKartStint stint =
                statisticsService.getLastStint(20).orElseThrow();

        assertEquals(1, stint.recordedLaps());
        assertEquals(53000L, stint.bestLapMillis());
        assertEquals(19, stint.firstRecordedLapNumber());
    }

    @Test
    void shouldReturnUnknownStatisticsWithoutReliablePostRecoveryLaps() {

        publishLaps(
                lap(10, 16, 125000L, FIRST_ENTRY.plusSeconds(120)),
                lap(10, 17, 49000L, RECOVERY_TIME.minusSeconds(30)),
                lap(10, 18, 48000L, RECOVERY_TIME)
        );

        LiveKartStint stint =
                statisticsService.getLastStint(20).orElseThrow();

        assertEquals(0, stint.recordedLaps());
        assertNull(stint.bestLapMillis());
        assertNull(stint.averageLapMillis());
        assertNull(stint.firstRecordedLapNumber());
        assertNull(stint.lastRecordedLapNumber());
    }

    @Test
    void shouldPreservePitQueueAndEnrichCorrectKartsAfterRecovery() {

        publishLaps(
                lap(10, 14, 53000L, FIRST_ENTRY.minusSeconds(60)),
                lap(10, 15, 52000L, FIRST_ENTRY.minusSeconds(10)),
                lap(10, 18, 47000L, RECOVERY_TIME),
                lap(10, 19, 54000L, RECOVERY_TIME.plusSeconds(55)),
                lap(10, 20, 55000L, RECOVERY_TIME.plusSeconds(110))
        );

        when(pitService.getPitState())
                .thenReturn(new LivePitStateDto(
                        true,
                        true,
                        GENERATION,
                        SESSION_ID,
                        List.of(new LivePitLaneDto(
                                1,
                                List.of(
                                        new LivePitKartDto(22, null, null, 0),
                                        new LivePitKartDto(10, null, null, 0),
                                        new LivePitKartDto(20, null, null, 0)
                                )
                        )),
                        List.of(nextStop),
                        1
                ));

        LivePitStateDto state =
                statisticsService.getPitStateWithStatistics();

        List<LivePitKartDto> karts =
                state.pitLanes().get(0).karts();

        assertEquals(
                List.of(22, 10, 20),
                karts.stream()
                        .map(LivePitKartDto::kartNumber)
                        .toList()
        );

        assertNull(karts.get(0).bestLapMillis());
        assertNull(karts.get(0).averageLapMillis());
        assertEquals(0, karts.get(0).recordedLaps());

        assertEquals(52000L, karts.get(1).bestLapMillis());
        assertEquals(52500.0, karts.get(1).averageLapMillis(), 0.001);
        assertEquals(2, karts.get(1).recordedLaps());

        assertEquals(54000L, karts.get(2).bestLapMillis());
        assertEquals(54500.0, karts.get(2).averageLapMillis(), 0.001);
        assertEquals(2, karts.get(2).recordedLaps());

        assertEquals(List.of(nextStop), state.activePitStops());
        assertEquals(1, state.completedPitStops());
    }
}