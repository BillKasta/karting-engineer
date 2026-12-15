package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PixelcomSessionTrackerTest {

    private PixelcomSessionTracker tracker;

    private static final String RACE_NAME =
            "Endurance Race";

    private static final Instant BASE_TIME =
            Instant.parse("2026-12-15T12:00:00Z");

    @BeforeEach
    void setUp() {

        tracker = new PixelcomSessionTracker();
    }

    private LiveRaceSnapshot snapshot(
            String name,
            Long elapsedMillis,
            int secondsAfterBase,
            Integer... laps) {

        List<LiveTimingEntry> entries =
                new ArrayList<>();

        for (int i = 0; i < laps.length; i++) {

            entries.add(
                    new LiveTimingEntry(
                            "team-" + (i + 1),
                            "Team " + (i + 1),
                            null,
                            i + 1,
                            i + 10,
                            laps[i],
                            53000L,
                            52500L,
                            null,
                            null,
                            false,
                            null
                    )
            );
        }

        return new LiveRaceSnapshot(
                TimingProviderType.PIXELCOM,
                null,
                name,
                LiveSessionType.UNKNOWN,
                LiveSessionStatus.UNKNOWN,
                null,
                elapsedMillis,
                null,
                null,
                BASE_TIME.plusSeconds(secondsAfterBase),
                entries
        );
    }

    private LiveRaceSnapshot initializeRace() {

        return tracker.accept(
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                )
        ).orElseThrow();
    }

    @Test
    void shouldCreateSessionIdForFirstSnapshot() {

        LiveRaceSnapshot result = initializeRace();

        assertNotNull(result.sessionId());

        assertTrue(
                result.sessionId().startsWith("pixelcom-")
        );

        assertEquals(
                tracker.getSessionId(),
                result.sessionId()
        );
    }

    @Test
    void shouldPreserveSessionIdDuringNormalProgress() {

        LiveRaceSnapshot first = initializeRace();

        LiveRaceSnapshot second = tracker.accept(
                snapshot(
                        RACE_NAME,
                        960000L,
                        60,
                        16, 15, 15
                )
        ).orElseThrow();

        assertEquals(
                first.sessionId(),
                second.sessionId()
        );
    }

    @Test
    void shouldPreserveSessionIdAfterConnectionLoss() {

        LiveRaceSnapshot first = initializeRace();

        LiveRaceSnapshot restored = tracker.accept(
                snapshot(
                        RACE_NAME,
                        1200000L,
                        300,
                        20, 19, 19
                )
        ).orElseThrow();

        assertEquals(
                first.sessionId(),
                restored.sessionId()
        );
    }

    @Test
    void shouldNotResetSessionAfterSingleSuspiciousSnapshot() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                10000L,
                                60,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    @Test
    void shouldCreateNewSessionAfterConfirmedReset() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                10000L,
                                60,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        LiveRaceSnapshot nextRace = tracker.accept(
                snapshot(
                        RACE_NAME,
                        20000L,
                        70,
                        0, 0, 0
                )
        ).orElseThrow();

        assertNotEquals(
                first.sessionId(),
                nextRace.sessionId()
        );
    }

    @Test
    void shouldRecoverAfterTemporaryIncorrectData() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                10000L,
                                60,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        LiveRaceSnapshot restored = tracker.accept(
                snapshot(
                        RACE_NAME,
                        970000L,
                        70,
                        16, 15, 15
                )
        ).orElseThrow();

        assertEquals(
                first.sessionId(),
                restored.sessionId()
        );
    }

    @Test
    void shouldNotResetSessionForNameChangeAlone() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                "Renamed Endurance Race",
                                960000L,
                                60,
                                16, 15, 15
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    @Test
    void shouldDetectConfirmedRaceWithDifferentName() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                "New Race",
                                10000L,
                                60,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        LiveRaceSnapshot nextRace = tracker.accept(
                snapshot(
                        "New Race",
                        20000L,
                        70,
                        0, 0, 0
                )
        ).orElseThrow();

        assertNotEquals(
                first.sessionId(),
                nextRace.sessionId()
        );
    }

    @Test
    void shouldRejectEmptySnapshot() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                0L,
                                60
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    @Test
    void shouldRejectOlderSnapshot() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                10000L,
                                -10,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    @Test
    void shouldNotConfirmResetWithUnchangedRaceTime() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(
                snapshot(
                        RACE_NAME,
                        10000L,
                        60,
                        0, 0, 0
                )
        );

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                10000L,
                                70,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    @Test
    void shouldClearSessionAfterManualReset() {

        LiveRaceSnapshot first = initializeRace();

        tracker.reset();

        assertNull(tracker.getSessionId());

        LiveRaceSnapshot second = initializeRace();

        assertNotEquals(
                first.sessionId(),
                second.sessionId()
        );
    }
}