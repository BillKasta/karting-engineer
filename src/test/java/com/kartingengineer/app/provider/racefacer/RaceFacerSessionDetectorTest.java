package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerSessionDetectorTest {

    private static final Instant BASE_TIME =
            Instant.parse("2026-12-16T12:00:00Z");

    private static final String RACE_NAME =
            "Endurance Race";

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

    private LiveRaceSnapshot runningRace() {

        return snapshot(
                RACE_NAME,
                LiveSessionStatus.RUNNING,
                600000L,
                0,
                15, 14, 14
        );
    }

    private void assertSameSession(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        assertEquals(
                RaceFacerSessionDetector.Result.SAME_SESSION,
                RaceFacerSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    private void assertNewSession(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        assertEquals(
                RaceFacerSessionDetector.Result.NEW_SESSION,
                RaceFacerSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    private void assertUncertain(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        assertEquals(
                RaceFacerSessionDetector.Result.UNCERTAIN,
                RaceFacerSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    // ==================================================
    // SAME SESSION
    // ==================================================

    @Test
    void shouldRecognizeNormalRaceProgress() {

        assertSameSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        540000L,
                        60,
                        16, 15, 15
                )
        );
    }

    @Test
    void shouldRecognizeSameSessionAfterReconnection() {

        assertSameSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        300000L,
                        300,
                        20, 19, 19
                )
        );
    }

    @Test
    void shouldAcceptUnchangedLapCounts() {

        assertSameSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        580000L,
                        20,
                        15, 14, 14
                )
        );
    }

    @Test
    void shouldAcceptUnchangedRemainingTime() {

        assertSameSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        600000L,
                        5,
                        16, 14, 14
                )
        );
    }

    @Test
    void shouldIgnoreSingleLapCorrection() {

        assertSameSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        540000L,
                        60,
                        14, 15, 15
                )
        );
    }

    @Test
    void shouldPreserveSessionAfterKartChange() {

        LiveRaceSnapshot current =
                customSnapshot(

                        RACE_NAME,

                        LiveSessionStatus.RUNNING,

                        540000L,

                        60,

                        List.of(
                                entry("team-1", 25, 16),
                                entry("team-2", 11, 15),
                                entry("team-3", 12, 15)
                        )
                );

        assertSameSession(
                runningRace(),
                current
        );
    }

    @Test
    void shouldIgnoreWhitespaceInSessionName() {

        assertSameSession(

                runningRace(),

                snapshot(
                        " Endurance Race ",
                        LiveSessionStatus.RUNNING,
                        540000L,
                        60,
                        16, 15, 15
                )
        );
    }

    @Test
    void shouldPreserveSessionWhenRaceFinishes() {

        assertSameSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.FINISHED,
                        0L,
                        600,
                        26, 25, 25
                )
        );
    }

    // ==================================================
    // NEW SESSION
    // ==================================================

    @Test
    void shouldDetectResetWithSameRaceName() {

        assertNewSession(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        0, 0, 0
                )
        );
    }

    @Test
    void shouldDetectResetWithDifferentRaceName() {

        assertNewSession(

                runningRace(),

                snapshot(
                        "New Race",
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        0, 0, 1
                )
        );
    }

    @Test
    void shouldDetectResetWhenMostParticipantsReset() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        600000L,
                        0,
                        15, 14, 14, 13
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        0, 0, 1, 13
                );

        assertNewSession(
                previous,
                current
        );
    }

    @Test
    void shouldDetectNewRaceAfterFinishedSession() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.FINISHED,
                        0L,
                        0,
                        30, 29, 28
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        0, 0, 0
                );

        assertNewSession(
                previous,
                current
        );
    }

    @Test
    void shouldDetectNewRosterAfterFinishedRace() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.FINISHED,
                        0L,
                        0,
                        30, 29, 28
                );

        LiveRaceSnapshot current =
                customSnapshot(

                        RACE_NAME,

                        LiveSessionStatus.RUNNING,

                        1200000L,

                        60,

                        List.of(
                                entry("new-1", 10, 0),
                                entry("new-2", 11, 0),
                                entry("new-3", 12, 1)
                        )
                );

        assertNewSession(
                previous,
                current
        );
    }

    @Test
    void shouldDetectNewRosterAndNewRaceName() {

        LiveRaceSnapshot current =
                customSnapshot(

                        "Next Race",

                        LiveSessionStatus.WAITING,

                        1200000L,

                        60,

                        List.of(
                                entry("new-1", 10, 0),
                                entry("new-2", 11, 0),
                                entry("new-3", 12, 0)
                        )
                );

        assertNewSession(
                runningRace(),
                current
        );
    }

    // ==================================================
    // UNCERTAIN SESSION
    // ==================================================

    @Test
    void shouldBeUncertainForNameChangeAlone() {

        assertUncertain(

                runningRace(),

                snapshot(
                        "Renamed Race",
                        LiveSessionStatus.RUNNING,
                        540000L,
                        60,
                        16, 15, 15
                )
        );
    }

    @Test
    void shouldBeUncertainForTimeIncreaseAlone() {

        assertUncertain(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        16, 15, 15
                )
        );
    }

    @Test
    void shouldBeUncertainForLapResetAlone() {

        assertUncertain(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        540000L,
                        60,
                        0, 0, 0
                )
        );
    }

    @Test
    void shouldNotConfirmResetFromSingleParticipant() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        600000L,
                        0,
                        15
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        0
                );

        assertUncertain(
                previous,
                current
        );
    }

    @Test
    void shouldBeUncertainWithMissingRemainingTime() {

        assertUncertain(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        null,
                        60,
                        16, 15, 15
                )
        );
    }

    @Test
    void shouldBeUncertainWithEmptySnapshot() {

        assertUncertain(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.WAITING,
                        1200000L,
                        60
                )
        );
    }

    @Test
    void shouldRejectOlderSnapshot() {

        assertUncertain(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        -10,
                        0, 0, 0
                )
        );
    }

    @Test
    void shouldRejectEqualTimestamp() {

        assertUncertain(

                runningRace(),

                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        0,
                        0, 0, 0
                )
        );
    }

    @Test
    void shouldBeUncertainWithoutPreviousSnapshot() {

        assertUncertain(
                null,
                runningRace()
        );
    }

    @Test
    void shouldBeUncertainForNewRosterWithoutResetEvidence() {

        LiveRaceSnapshot current =
                customSnapshot(

                        RACE_NAME,

                        LiveSessionStatus.RUNNING,

                        540000L,

                        60,

                        List.of(
                                entry("new-1", 10, 15),
                                entry("new-2", 11, 14),
                                entry("new-3", 12, 14)
                        )
                );

        assertUncertain(
                runningRace(),
                current
        );
    }

    @Test
    void shouldNotConfirmResetWithInsufficientRosterCoverage() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        600000L,
                        0,
                        15, 14, 14, 13
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        LiveSessionStatus.RUNNING,
                        1200000L,
                        60,
                        0, 0
                );

        assertUncertain(
                previous,
                current
        );
    }
}