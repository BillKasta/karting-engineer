package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiveLapStartTrackingTest {

    private LiveLapHistoryService history;

    private static final Instant START =
            Instant.parse("2026-12-16T12:00:00Z");

    @BeforeEach
    void setUp() {

        history = new LiveLapHistoryService();
    }

    private LiveTimingEntry entry(
            String id,
            int laps) {

        return new LiveTimingEntry(
                id,
                "Team " + id,
                null,
                1,
                13,
                laps,
                53000L,
                52000L,
                LiveTimingGap.unknown(),
                LiveTimingGap.unknown(),
                false,
                null
        );
    }

    private LiveRaceSnapshot snapshot(
            String sessionId,
            Instant timestamp,
            LiveTimingEntry... entries) {

        return new LiveRaceSnapshot(
                TimingProviderType.RACEFACER,
                sessionId,
                "Endurance Race",
                LiveSessionType.ENDURANCE,
                LiveSessionStatus.RUNNING,
                7200000L,
                1200000L,
                6000000L,
                null,
                timestamp,
                List.of(entries)
        );
    }

    private LivePitStop createStop(
            Instant officialLapStart,
            Instant observedLapStart) {

        return new LivePitStop(
                1L,
                1L,
                "race-1",
                "29",
                "Team Fire",
                1,
                13,
                21,
                20,
                START.plusSeconds(40),
                officialLapStart,
                null,
                null,
                null,
                null,
                observedLapStart
        );
    }

    @Test
    void shouldNotInventStartFromInitialSnapshot() {

        LiveRaceSnapshot initial = snapshot(
                "race-1",
                START,
                entry("29", 20)
        );

        history.acceptSnapshot(1L, initial);

        assertNull(
                history.getObservedLapStart(
                        1L,
                        initial,
                        "29",
                        20
                )
        );
    }

    @Test
    void shouldRecordStartWhenLapCountIncreases() {

        history.acceptSnapshot(
                1L,
                snapshot(
                        "race-1",
                        START,
                        entry("29", 19)
                )
        );

        LiveRaceSnapshot next = snapshot(
                "race-1",
                START.plusSeconds(53),
                entry("29", 20)
        );

        history.acceptSnapshot(1L, next);

        assertEquals(
                START.plusSeconds(53),
                history.getObservedLapStart(
                        1L,
                        next,
                        "29",
                        20
                )
        );
    }

    @Test
    void shouldPreserveStartDuringRepeatedUpdates() {

        history.acceptSnapshot(
                1L,
                snapshot(
                        "race-1",
                        START,
                        entry("29", 19)
                )
        );

        history.acceptSnapshot(
                1L,
                snapshot(
                        "race-1",
                        START.plusSeconds(53),
                        entry("29", 20)
                )
        );

        LiveRaceSnapshot repeated = snapshot(
                "race-1",
                START.plusSeconds(80),
                entry("29", 20)
        );

        history.acceptSnapshot(1L, repeated);

        assertEquals(
                START.plusSeconds(53),
                history.getObservedLapStart(
                        1L,
                        repeated,
                        "29",
                        20
                )
        );
    }

    @Test
    void shouldTrackEachParticipantSeparately() {

        history.acceptSnapshot(
                1L,
                snapshot(
                        "race-1",
                        START,
                        entry("29", 19),
                        entry("30", 19)
                )
        );

        LiveRaceSnapshot next = snapshot(
                "race-1",
                START.plusSeconds(53),
                entry("29", 20),
                entry("30", 19)
        );

        history.acceptSnapshot(1L, next);

        assertEquals(
                START.plusSeconds(53),
                history.getObservedLapStart(
                        1L,
                        next,
                        "29",
                        20
                )
        );

        assertNull(
                history.getObservedLapStart(
                        1L,
                        next,
                        "30",
                        19
                )
        );
    }

    @Test
    void shouldClearLapStartAfterSessionChange() {

        history.acceptSnapshot(
                1L,
                snapshot(
                        "race-1",
                        START,
                        entry("29", 19)
                )
        );

        history.acceptSnapshot(
                1L,
                snapshot(
                        "race-1",
                        START.plusSeconds(53),
                        entry("29", 20)
                )
        );

        LiveRaceSnapshot newSession = snapshot(
                "race-2",
                START.plusSeconds(100),
                entry("29", 1)
        );

        history.acceptSnapshot(1L, newSession);

        assertNull(
                history.getObservedLapStart(
                        1L,
                        newSession,
                        "29",
                        1
                )
        );
    }

    @Test
    void shouldStartTimerFromObservedLap() {

        LivePitStop stop = createStop(
                null,
                START
        );

        assertEquals(
                START,
                stop.internalTimerStart()
        );

        assertTrue(
                stop.isInternalTimerEstimated()
        );
    }

    @Test
    void shouldPreferOfficialLapTimestamp() {

        LivePitStop stop = createStop(
                START,
                START.plusSeconds(2)
        );

        assertEquals(
                START,
                stop.internalTimerStart()
        );

        assertFalse(
                stop.isInternalTimerEstimated()
        );
    }

    @Test
    void shouldFallbackToPitDeclaration() {

        LivePitStop stop = createStop(
                null,
                null
        );

        assertEquals(
                START.plusSeconds(40),
                stop.internalTimerStart()
        );

        assertTrue(
                stop.isInternalTimerEstimated()
        );
    }

    @Test
    void shouldPreserveFullInternalMeasurement() {

        LivePitStop active = createStop(
                null,
                START
        );

        LivePitStop completed = active.complete(
                START.plusSeconds(123),
                123000L,
                START.plusSeconds(124)
        );

        assertEquals(
                123000L,
                completed.pitLapTimeMillis()
        );

        assertEquals(
                124000L,
                completed.internalElapsedMillis()
        );

        assertEquals(
                START,
                completed.internalTimerStart()
        );
    }
}