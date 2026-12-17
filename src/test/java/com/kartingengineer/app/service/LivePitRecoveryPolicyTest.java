package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LivePitRecoveryPolicyTest {

    private static final Instant ENTRY_TIME =
            Instant.parse("2026-12-15T12:00:00Z");

    private static final String SESSION_ID =
            "pixelcom-race-1";

    private LivePitStop activeStop;

    @BeforeEach
    void setUp() {

        activeStop = new LivePitStop(
                1L,
                2L,
                SESSION_ID,
                "team-1",
                "Team Fire",
                1,
                10,
                20,
                15,
                ENTRY_TIME,
                null,
                null,
                null
        );
    }

    private LiveTimingEntry participant(
            String id,
            Integer kart,
            Integer laps,
            Long lastLap,
            Boolean inPit) {

        return new LiveTimingEntry(
                id,
                "Team " + id,
                null,
                1,
                kart,
                laps,
                lastLap,
                52500L,
                null,
                null,
                inPit,
                null
        );
    }

    private LiveRaceSnapshot snapshot(
            String sessionId,
            Instant receivedAt,
            LiveSessionStatus status,
            List<LiveTimingEntry> entries) {

        return new LiveRaceSnapshot(
                TimingProviderType.PIXELCOM,
                sessionId,
                "Endurance Race",
                LiveSessionType.UNKNOWN,
                status,
                3600000L,
                1200000L,
                2400000L,
                null,
                receivedAt,
                entries
        );
    }

    private LiveRaceSnapshot recoveredSnapshot(
            Integer kart,
            Integer laps,
            Long lastLap,
            Boolean inPit) {

        return snapshot(
                SESSION_ID,
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.RUNNING,
                List.of(
                        participant(
                                "team-1",
                                kart,
                                laps,
                                lastLap,
                                inPit
                        )
                )
        );
    }

    // ==================================================
    // PIT RECOVERY
    // ==================================================

    @Test
    void shouldRecoverPitAfterMissingSeveralLaps() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, 18, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRecoverWhenInPitInformationIsUnavailable() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, 18, 53000L, null
                        )
                )
        );
    }

    @Test
    void shouldNotRecoverImmediateNextLapWithValidTime() {

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, 16, 125000L, false
                        )
                )
        );
    }

    @Test
    void shouldNotRecoverWithoutLapProgress() {

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, 15, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRecoverRegardlessOfProviderKart() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                30, 18, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRecoverRegardlessOfProviderPitFlag() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, 18, 53000L, true
                        )
                )
        );
    }

    @Test
    void shouldRejectMissingLapCount() {

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, null, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRecoverWithoutLapTime() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                20, 18, null, false
                        )
                )
        );
    }

    @Test
    void shouldRejectInvalidLapTime() {

        assertThrows(
                IllegalArgumentException.class,
                () -> recoveredSnapshot(
                        20, 18, 0L, false
                )
        );
    }

    // ==================================================
    // SESSION VALIDATION
    // ==================================================

    @Test
    void shouldRejectDifferentSession() {

        LiveRaceSnapshot data = snapshot(
                "pixelcom-race-2",
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.RUNNING,
                List.of(
                        participant(
                                "team-1",
                                20,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    @Test
    void shouldRejectUnknownSessionWhenStopHasSessionId() {

        LiveRaceSnapshot data = snapshot(
                null,
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.RUNNING,
                List.of(
                        participant(
                                "team-1",
                                20,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    @Test
    void shouldRejectOlderSnapshot() {

        LiveRaceSnapshot data = snapshot(
                SESSION_ID,
                ENTRY_TIME.minusSeconds(10),
                LiveSessionStatus.RUNNING,
                List.of(
                        participant(
                                "team-1",
                                20,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    // ==================================================
    // PARTICIPANT VALIDATION
    // ==================================================

    @Test
    void shouldRecoverDespiteDuplicateProviderKartNumbers() {

        LiveRaceSnapshot data = snapshot(
                SESSION_ID,
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.RUNNING,
                List.of(
                        participant(
                                "team-1",
                                20,
                                18,
                                53000L,
                                false
                        ),
                        participant(
                                "team-2",
                                20,
                                17,
                                54000L,
                                false
                        )
                )
        );

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    @Test
    void shouldRejectMissingParticipant() {

        LiveRaceSnapshot data = snapshot(
                SESSION_ID,
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.RUNNING,
                List.of(
                        participant(
                                "team-2",
                                20,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    @Test
    void shouldRejectPausedSession() {

        LiveRaceSnapshot data = snapshot(
                SESSION_ID,
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.PAUSED,
                List.of(
                        participant(
                                "team-1",
                                20,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    @Test
    void shouldRejectDuplicateParticipant() {

        assertThrows(
                IllegalArgumentException.class,
                () -> snapshot(
                        SESSION_ID,
                        ENTRY_TIME.plusSeconds(240),
                        LiveSessionStatus.RUNNING,
                        List.of(
                                participant(
                                        "team-1",
                                        20,
                                        18,
                                        53000L,
                                        false
                                ),
                                participant(
                                        "team-1",
                                        30,
                                        18,
                                        53000L,
                                        false
                                )
                        )
                )
        );
    }

    // ==================================================
    // NEW MANUAL PIT RULES
    // ==================================================

    @Test
    void shouldRecoverWhenProviderKartRemainsUnchanged() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                10, 18, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRecoverWhenProviderKartIsMissing() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                null, 18, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRecoverNextLapWithoutLapTime() {

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                10, 16, null, false
                        )
                )
        );
    }

    @Test
    void shouldNotRecoverNextLapWithKnownTimeAndUnchangedKart() {

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                10, 16, 125000L, false
                        )
                )
        );
    }

    @Test
    void shouldRejectDecreasedLapCount() {

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        recoveredSnapshot(
                                10, 14, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldNotRecoverAlreadyCompletedPit() {

        LivePitStop completed = activeStop.complete(
                ENTRY_TIME.plusSeconds(125),
                125000L
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        completed,
                        recoveredSnapshot(
                                10, 18, 53000L, false
                        )
                )
        );
    }

    @Test
    void shouldRejectWaitingSession() {

        LiveRaceSnapshot data = snapshot(
                SESSION_ID,
                ENTRY_TIME.plusSeconds(240),
                LiveSessionStatus.WAITING,
                List.of(
                        participant(
                                "team-1",
                                10,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertFalse(
                LivePitRecoveryPolicy.canRecover(
                        activeStop,
                        data
                )
        );
    }

    @Test
    void shouldRecoverRaceFacerWithoutSessionId() {

        LivePitStop raceFacerStop = new LivePitStop(
                1L,
                2L,
                null,
                "team-1",
                "Team Fire",
                1,
                10,
                20,
                15,
                ENTRY_TIME,
                null,
                null,
                null
        );

        LiveRaceSnapshot data = new LiveRaceSnapshot(
                TimingProviderType.RACEFACER,
                null,
                "Endurance Race",
                LiveSessionType.ENDURANCE,
                LiveSessionStatus.RUNNING,
                null,
                null,
                2400000L,
                null,
                ENTRY_TIME.plusSeconds(240),
                List.of(
                        participant(
                                "team-1",
                                10,
                                18,
                                53000L,
                                false
                        )
                )
        );

        assertTrue(
                LivePitRecoveryPolicy.canRecover(
                        raceFacerStop,
                        data
                )
        );
    }
}