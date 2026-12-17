package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiveDataAvailabilityPolicyTest {

    private static final Instant NOW =
            Instant.parse("2026-12-16T10:00:00Z");

    // ==================================================
    // NORMAL RACE ACTIVITY
    // ==================================================

    @Test
    void shouldAllowRecentlyReceivedSnapshot() {

        assertTrue(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTED,
                        2
                )
        );
    }

    @Test
    void shouldAllowSnapshotAfterTenSecondsWithoutLap() {

        assertTrue(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTED,
                        10
                )
        );
    }

    @Test
    void shouldAllowSnapshotAfterThirtySecondsWithoutLap() {

        assertTrue(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTED,
                        30
                )
        );
    }

    @Test
    void shouldAllowSnapshotAfterSixtySecondsWithoutLap() {

        assertTrue(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTED,
                        60
                )
        );
    }

    @Test
    void shouldNotExpireAcceptedSnapshotOnlyBecauseOfAge() {

        assertTrue(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTED,
                        120
                )
        );
    }

    // ==================================================
    // PROVIDER INDEPENDENCE
    // ==================================================

    @Test
    void shouldApplySamePolicyToPixelcom() {

        assertTrue(
                isAvailable(
                        TimingProviderType.PIXELCOM,
                        ConnectionStatus.CONNECTED,
                        120
                )
        );
    }

    @Test
    void shouldApplySamePolicyToKartTimer() {

        assertTrue(
                isAvailable(
                        TimingProviderType.KART_TIMER,
                        ConnectionStatus.CONNECTED,
                        120
                )
        );
    }

    // ==================================================
    // CONNECTION PROTECTION
    // ==================================================

    @Test
    void shouldRejectDisconnectedProvider() {

        assertFalse(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.DISCONNECTED,
                        1
                )
        );
    }

    @Test
    void shouldRejectConnectingProvider() {

        assertFalse(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTING,
                        1
                )
        );
    }

    @Test
    void shouldRejectReconnectingProvider() {

        assertFalse(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.RECONNECTING,
                        1
                )
        );
    }

    @Test
    void shouldRejectStaleProvider() {

        assertFalse(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.STALE,
                        1
                )
        );
    }

    @Test
    void shouldRejectProviderError() {

        assertFalse(
                isAvailable(
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.ERROR,
                        1
                )
        );
    }

    // ==================================================
    // SNAPSHOT PROTECTION
    // ==================================================

    @Test
    void shouldRejectMissingSnapshot() {

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        createConnection(
                                TimingProviderType.RACEFACER,
                                ConnectionStatus.CONNECTED
                        ),
                        null,
                        NOW
                )
        );
    }

    @Test
    void shouldRejectMissingConnectionInfo() {

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        null,
                        createSnapshot(
                                TimingProviderType.RACEFACER,
                                NOW,
                                List.of(createEntry())
                        ),
                        NOW
                )
        );
    }

    @Test
    void shouldRejectEmptyParticipantList() {

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        createConnection(
                                TimingProviderType.RACEFACER,
                                ConnectionStatus.CONNECTED
                        ),
                        createSnapshot(
                                TimingProviderType.RACEFACER,
                                NOW,
                                List.of()
                        ),
                        NOW
                )
        );
    }

    @Test
    void shouldRejectProviderMismatch() {

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        createConnection(
                                TimingProviderType.PIXELCOM,
                                ConnectionStatus.CONNECTED
                        ),
                        createSnapshot(
                                TimingProviderType.RACEFACER,
                                NOW,
                                List.of(createEntry())
                        ),
                        NOW
                )
        );
    }

    @Test
    void shouldRejectFutureSnapshot() {

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        createConnection(
                                TimingProviderType.RACEFACER,
                                ConnectionStatus.CONNECTED
                        ),
                        createSnapshot(
                                TimingProviderType.RACEFACER,
                                NOW.plusSeconds(5),
                                List.of(createEntry())
                        ),
                        NOW
                )
        );
    }

    @Test
    void shouldRejectMissingCurrentTime() {

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        createConnection(
                                TimingProviderType.RACEFACER,
                                ConnectionStatus.CONNECTED
                        ),
                        createSnapshot(
                                TimingProviderType.RACEFACER,
                                NOW,
                                List.of(createEntry())
                        ),
                        null
                )
        );
    }

    // ==================================================
    // OPERATING MODE PROTECTION
    // ==================================================

    @Test
    void shouldRejectSimulationMode() {

        ProviderConnectionInfo connectionInfo =
                new ProviderConnectionInfo(
                        OperatingMode.SIMULATION,
                        TimingProviderType.RACEFACER,
                        ConnectionStatus.CONNECTED,
                        NOW.minusSeconds(300),
                        NOW,
                        "Connected"
                );

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        connectionInfo,
                        createSnapshot(
                                TimingProviderType.RACEFACER,
                                NOW,
                                List.of(createEntry())
                        ),
                        NOW
                )
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private boolean isAvailable(
            TimingProviderType providerType,
            ConnectionStatus status,
            long snapshotAgeSeconds) {

        return LiveDataAvailabilityPolicy.isAvailable(
                createConnection(
                        providerType,
                        status
                ),
                createSnapshot(
                        providerType,
                        NOW.minusSeconds(snapshotAgeSeconds),
                        List.of(createEntry())
                ),
                NOW
        );
    }

    private ProviderConnectionInfo createConnection(
            TimingProviderType providerType,
            ConnectionStatus status) {

        return new ProviderConnectionInfo(
                OperatingMode.LIVE,
                providerType,
                status,
                NOW.minusSeconds(300),
                NOW,
                status.name()
        );
    }

    private LiveRaceSnapshot createSnapshot(
            TimingProviderType providerType,
            Instant receivedAt,
            List<LiveTimingEntry> entries) {

        return new LiveRaceSnapshot(
                providerType,
                "session-1",
                "Endurance Race",
                LiveSessionType.ENDURANCE,
                LiveSessionStatus.RUNNING,
                3600000L,
                900000L,
                2700000L,
                null,
                receivedAt,
                entries
        );
    }

    private LiveTimingEntry createEntry() {

        return new LiveTimingEntry(
                "team-1",
                "Team Fire",
                null,
                1,
                10,
                15,
                53000L,
                52500L,
                null,
                null,
                false,
                null
        );
    }
}