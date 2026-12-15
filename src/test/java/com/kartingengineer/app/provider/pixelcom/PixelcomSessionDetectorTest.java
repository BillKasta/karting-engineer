package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PixelcomSessionDetectorTest {

    private static final Instant BASE_TIME =
            Instant.parse("2026-12-15T12:00:00Z");

    private static final String RACE_NAME =
            "Endurance Race";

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

    // ==================================================
    // SAME SESSION
    // ==================================================

    @Test
    void shouldRecognizeNormalRaceProgress() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        960000L,
                        60,
                        16, 15, 15
                );

        assertEquals(
                PixelcomSessionDetector.Result.SAME_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldRecognizeSameSessionAfterConnectionLoss() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        1200000L,
                        300,
                        20, 19, 19
                );

        assertEquals(
                PixelcomSessionDetector.Result.SAME_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldAcceptUnchangedRaceData() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        900000L,
                        60,
                        15, 14, 14
                );

        assertEquals(
                PixelcomSessionDetector.Result.SAME_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldNotResetRaceForSingleLapCorrection() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        960000L,
                        60,
                        14, 15, 15
                );

        assertEquals(
                PixelcomSessionDetector.Result.SAME_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldIgnoreWhitespaceInRaceName() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        " Endurance Race ",
                        960000L,
                        60,
                        16, 15, 15
                );

        assertEquals(
                PixelcomSessionDetector.Result.SAME_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    // ==================================================
    // NEW SESSION
    // ==================================================

    @Test
    void shouldDetectDifferentRaceName() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        "New Endurance Race",
                        10000L,
                        60,
                        0, 0, 0
                );

        assertEquals(
                PixelcomSessionDetector.Result.NEW_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldDetectNewRaceWithSameName() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        3570000L,
                        0,
                        65, 64, 63
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        10000L,
                        60,
                        0, 0, 0
                );

        assertEquals(
                PixelcomSessionDetector.Result.NEW_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldDetectRaceWhenMostParticipantsReset() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        1800000L,
                        0,
                        35, 34, 33, 32
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        10000L,
                        60,
                        0, 0, 1, 32
                );

        assertEquals(
                PixelcomSessionDetector.Result.NEW_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldDetectRaceResetAfterReconnection() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        3500000L,
                        0,
                        60, 59, 58
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        50000L,
                        300,
                        1, 0, 0
                );

        assertEquals(
                PixelcomSessionDetector.Result.NEW_SESSION,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    // ==================================================
    // UNCERTAIN SESSION
    // ==================================================

    @Test
    void shouldBeUncertainWhenOnlyTimeResets() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        10000L,
                        60,
                        15, 14, 14
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWhenOnlyLapsReset() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        960000L,
                        60,
                        0, 0, 0
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWhenOnlyOneParticipantExists() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        10000L,
                        60,
                        0
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWhenElapsedTimeIsMissing() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        null,
                        60,
                        16, 15, 15
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWhenCurrentRaceIsEmpty() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        0L,
                        60
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldRejectOlderSnapshotForSessionDetection() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        60,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        10000L,
                        0,
                        0, 0, 0
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWithoutPreviousSnapshot() {

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        10000L,
                        60,
                        0, 0, 0
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        null,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWhenRaceNameIsMissing() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        null,
                        960000L,
                        60,
                        16, 15, 15
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }

    @Test
    void shouldBeUncertainWhenTimeDecreasesSlightly() {

        LiveRaceSnapshot previous =
                snapshot(
                        RACE_NAME,
                        900000L,
                        0,
                        15, 14, 14
                );

        LiveRaceSnapshot current =
                snapshot(
                        RACE_NAME,
                        895000L,
                        60,
                        15, 14, 14
                );

        assertEquals(
                PixelcomSessionDetector.Result.UNCERTAIN,
                PixelcomSessionDetector.detect(
                        previous,
                        current
                )
        );
    }
}