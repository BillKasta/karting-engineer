package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerSessionTrackerTest {

    private RaceFacerSessionTracker tracker;

    private static final Instant BASE_TIME =
            Instant.parse("2026-12-16T12:00:00Z");

    private static final String RACE_NAME =
            "Endurance Race";

    @BeforeEach
    void setUp() {

        tracker = new RaceFacerSessionTracker();
    }

    // ==================================================
    // TEST DATA
    // ==================================================

    private LiveTimingEntry entry(
            String id,
            int kart,
            Integer laps) {

        return new LiveTimingEntry(

                id,

                "Team " + id,

                null,

                1,

                kart,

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
            String name,
            LiveSessionStatus status,
            Long remainingMillis,
            int secondsAfterBase,
            Integer... laps) {

        List<LiveTimingEntry> entries =
                new ArrayList<>();

        for (int i = 0; i < laps.length; i++) {

            entries.add(
                    entry(
                            "team-" + (i + 1),
                            i + 10,
                            laps[i]
                    )
            );
        }

        return customSnapshot(
                name,
                status,
                remainingMillis,
                secondsAfterBase,
                entries
        );
    }

    private LiveRaceSnapshot customSnapshot(
            String name,
            LiveSessionStatus status,
            Long remainingMillis,
            int secondsAfterBase,
            List<LiveTimingEntry> entries) {

        return new LiveRaceSnapshot(

                TimingProviderType.RACEFACER,

                null,

                name,

                LiveSessionType.ENDURANCE,

                status,

                null,

                null,

                remainingMillis,

                null,

                BASE_TIME.plusSeconds(secondsAfterBase),

                entries
        );
    }

    private LiveRaceSnapshot initializeRace() {

        return tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        600000L,
                        0,
                        15, 14, 14
                )
        ).orElseThrow();
    }

    private LiveRaceSnapshot createCandidate() {

        return snapshot(
                RACE_NAME,
                LiveSessionStatus.RUNNING,
                1200000L,
                60,
                0, 0, 0
        );
    }

    // ==================================================
    // INITIAL SESSION
    // ==================================================

    @Test
    void shouldCreateSessionIdForFirstSnapshot() {

        LiveRaceSnapshot first = initializeRace();

        assertNotNull(first.sessionId());

        assertTrue(
                first.sessionId().startsWith("racefacer-")
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    @Test
    void shouldPreserveOriginalSnapshotData() {

        LiveRaceSnapshot first = initializeRace();

        assertEquals(
                TimingProviderType.RACEFACER,
                first.providerType()
        );

        assertEquals(
                RACE_NAME,
                first.sessionName()
        );

        assertEquals(
                600000L,
                first.remainingTimeMillis()
        );

        assertEquals(
                BASE_TIME,
                first.receivedAt()
        );

        assertEquals(
                3,
                first.entries().size()
        );
    }

    // ==================================================
    // SAME SESSION
    // ==================================================

    @Test
    void shouldPreserveSessionDuringNormalProgress() {

        LiveRaceSnapshot first = initializeRace();

        LiveRaceSnapshot next = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        540000L,
                        60,
                        16, 15, 15
                )
        ).orElseThrow();

        assertEquals(
                first.sessionId(),
                next.sessionId()
        );
    }

    @Test
    void shouldPreserveSessionAfterReconnection() {

        LiveRaceSnapshot first = initializeRace();

        LiveRaceSnapshot restored = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        300000L,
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
    void shouldPreserveSessionWhenRaceFinishes() {

        LiveRaceSnapshot first = initializeRace();

        LiveRaceSnapshot finished = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.FINISHED,
                        0L,
                        600,
                        26, 25, 25
                )
        ).orElseThrow();

        assertEquals(
                first.sessionId(),
                finished.sessionId()
        );

        assertEquals(
                LiveSessionStatus.FINISHED,
                finished.sessionStatus()
        );
    }

    // ==================================================
    // CANDIDATE SESSION
    // ==================================================

    @Test
    void shouldNotResetSessionAfterSingleCandidate() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        createCandidate()
                ).isEmpty()
        );

        assertTrue(
                tracker.hasPendingCandidate()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );

        assertEquals(
                first,
                tracker.getAcceptedSnapshot()
                        .orElseThrow()
        );
    }

    @Test
    void shouldConfirmNewSessionAfterTimeProgress() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        LiveRaceSnapshot next = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1190000L,
                        70,
                        0, 0, 0
                )
        ).orElseThrow();

        assertNotEquals(
                first.sessionId(),
                next.sessionId()
        );

        assertFalse(
                tracker.hasPendingCandidate()
        );
    }

    @Test
    void shouldConfirmNewSessionAfterLapProgress() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        LiveRaceSnapshot next = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        70,
                        1, 0, 0
                )
        ).orElseThrow();

        assertNotEquals(
                first.sessionId(),
                next.sessionId()
        );
    }

    @Test
    void shouldNotConfirmWithoutRaceProgress() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                LiveSessionStatus.RUNNING,
                                1200000L,
                                70,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );

        assertTrue(
                tracker.hasPendingCandidate()
        );
    }

    @Test
    void shouldConfirmAfterRepeatedCandidateData() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        70,
                        0, 0, 0
                )
        );

        LiveRaceSnapshot next = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1190000L,
                        80,
                        0, 0, 0
                )
        ).orElseThrow();

        assertNotEquals(
                first.sessionId(),
                next.sessionId()
        );
    }

    // ==================================================
    // TEMPORARY INCORRECT DATA
    // ==================================================

    @Test
    void shouldRestoreOldSessionAfterFalseCandidate() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        LiveRaceSnapshot restored = tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        530000L,
                        70,
                        16, 15, 15
                )
        ).orElseThrow();

        assertEquals(
                first.sessionId(),
                restored.sessionId()
        );

        assertFalse(
                tracker.hasPendingCandidate()
        );
    }

    @Test
    void shouldNotResetForNameChangeAlone() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                "Renamed Race",
                                LiveSessionStatus.RUNNING,
                                540000L,
                                60,
                                16, 15, 15
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );

        assertFalse(
                tracker.hasPendingCandidate()
        );
    }

    @Test
    void shouldNotResetForTimeIncreaseAlone() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                LiveSessionStatus.RUNNING,
                                1200000L,
                                60,
                                16, 15, 15
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );

        assertFalse(
                tracker.hasPendingCandidate()
        );
    }

    @Test
    void shouldNotResetForLapResetAlone() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                LiveSessionStatus.RUNNING,
                                540000L,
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

    // ==================================================
    // NEW PARTICIPANT ROSTER
    // ==================================================

    @Test
    void shouldConfirmNewRosterAfterFinishedRace() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.FINISHED,
                        0L,
                        600,
                        26, 25, 25
                )
        ).orElseThrow();

        assertTrue(
                tracker.accept(
                        customSnapshot(
                                RACE_NAME,
                                LiveSessionStatus.WAITING,
                                1200000L,
                                660,
                                List.of(
                                        entry("new-1", 10, 0),
                                        entry("new-2", 11, 0),
                                        entry("new-3", 12, 0)
                                )
                        )
                ).isEmpty()
        );

        LiveRaceSnapshot next = tracker.accept(
                customSnapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1190000L,
                        670,
                        List.of(
                                entry("new-1", 10, 0),
                                entry("new-2", 11, 0),
                                entry("new-3", 12, 0)
                        )
                )
        ).orElseThrow();

        assertNotEquals(
                first.sessionId(),
                next.sessionId()
        );
    }

    @Test
    void shouldNotConfirmCandidateWithDifferentRoster() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        assertTrue(
                tracker.accept(
                        customSnapshot(
                                RACE_NAME,
                                LiveSessionStatus.RUNNING,
                                1190000L,
                                70,
                                List.of(
                                        entry("other-1", 10, 0),
                                        entry("other-2", 11, 0),
                                        entry("other-3", 12, 0)
                                )
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    // ==================================================
    // INVALID OR OLD DATA
    // ==================================================

    @Test
    void shouldRejectEmptySnapshot() {

        LiveRaceSnapshot first = initializeRace();

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                LiveSessionStatus.WAITING,
                                1200000L,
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
    void shouldRejectOlderSnapshotThanCandidate() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        assertTrue(
                tracker.accept(
                        snapshot(
                                RACE_NAME,
                                LiveSessionStatus.RUNNING,
                                1190000L,
                                50,
                                0, 0, 0
                        )
                ).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );

        assertTrue(
                tracker.hasPendingCandidate()
        );
    }

    @Test
    void shouldRejectDuplicateCandidateTimestamp() {

        LiveRaceSnapshot first = initializeRace();

        LiveRaceSnapshot candidate =
                createCandidate();

        tracker.accept(candidate);

        assertTrue(
                tracker.accept(candidate).isEmpty()
        );

        assertEquals(
                first.sessionId(),
                tracker.getSessionId()
        );
    }

    // ==================================================
    // MANUAL RESET
    // ==================================================

    @Test
    void shouldCreateNewSessionAfterManualReset() {

        LiveRaceSnapshot first = initializeRace();

        tracker.accept(createCandidate());

        tracker.reset();

        assertNull(
                tracker.getSessionId()
        );

        assertFalse(
                tracker.hasPendingCandidate()
        );

        assertTrue(
                tracker.getAcceptedSnapshot().isEmpty()
        );

        LiveRaceSnapshot second = initializeRace();

        assertNotEquals(
                first.sessionId(),
                second.sessionId()
        );
    }
}