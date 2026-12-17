package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.io.IOException;

import java.time.Instant;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PixelcomConnectionHealthIntegrationTest {

    private static final long GENERATION = 1L;

    private PixelcomAdapter adapter;

    private PixelcomHeartbeatMonitor monitor;

    private LiveTimingListener listener;

    private InputStream stream;

    private LiveRaceSnapshot originalSnapshot;

    @BeforeEach
    void setUp() {

        JsonMapper mapper =
                JsonMapper.builder().build();

        PixelcomDataParser parser =
                new PixelcomDataParser(mapper);

        adapter = new PixelcomAdapter(
                mapper,
                parser
        );

        listener = mock(LiveTimingListener.class);

        stream = mock(InputStream.class);

        monitor = (PixelcomHeartbeatMonitor)
                ReflectionTestUtils.getField(
                        adapter,
                        "heartbeatMonitor"
                );

        assertNotNull(monitor);

        ReflectionTestUtils.setField(
                adapter,
                "connectionGeneration",
                GENERATION
        );

        ReflectionTestUtils.setField(
                adapter,
                "listener",
                listener
        );

        ReflectionTestUtils.setField(
                adapter,
                "activeStream",
                stream
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTED
        );

        Instant oldTimestamp =
                Instant.now().minusSeconds(120);

        originalSnapshot =
                createSnapshot(oldTimestamp);

        ReflectionTestUtils.setField(
                adapter,
                "latestSnapshot",
                originalSnapshot
        );

        monitor.start(
                oldTimestamp.minusSeconds(10)
        );

        monitor.recordRaceData(oldTimestamp);
    }

    @AfterEach
    void tearDown() {

        adapter.disconnect();
    }

    // ==================================================
    // HEALTHY CONNECTION WITHOUT NEW RACE DATA
    // ==================================================

    @Test
    void shouldRemainConnectedWithRecentHeartbeat() {

        monitor.recordHeartbeat(
                Instant.now().minusSeconds(2)
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertSame(
                originalSnapshot,
                adapter.getLatestSnapshot()
                        .orElseThrow()
        );

        verifyNoInteractions(listener);
    }

    @Test
    void shouldNotExpireSnapshotDuringRaceEventSilence() {

        monitor.recordHeartbeat(
                Instant.now()
        );

        assertTrue(
                originalSnapshot.receivedAt().isBefore(
                        Instant.now().minusSeconds(90)
                )
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertSame(
                originalSnapshot,
                adapter.getLatestSnapshot()
                        .orElseThrow()
        );

        verifyNoInteractions(listener);
    }

    @Test
    void shouldPreserveRaceDataTimestampDuringHeartbeat() {

        Instant originalRaceDataTime =
                monitor.getLastRaceDataAt();

        Instant heartbeatTime =
                Instant.now();

        monitor.recordHeartbeat(
                heartbeatTime
        );

        adapter.checkHeartbeat();

        assertEquals(
                originalRaceDataTime,
                monitor.getLastRaceDataAt()
        );

        assertEquals(
                heartbeatTime,
                monitor.getLastHeartbeatAt()
        );

        assertEquals(
                heartbeatTime,
                monitor.getLastActivityAt()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );
    }

    @Test
    void shouldRemainConnectedWithRecentStreamActivity() {

        monitor.recordActivity(
                Instant.now().minusSeconds(5)
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertSame(
                originalSnapshot,
                adapter.getLatestSnapshot()
                        .orElseThrow()
        );

        verifyNoInteractions(listener);
    }

    // ==================================================
    // TRANSPORT TIMEOUT
    // ==================================================

    @Test
    void shouldReconnectWhenAllCommunicationStops() {

        monitor.recordActivity(
                Instant.now().minusSeconds(70)
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertNull(
                ReflectionTestUtils.getField(
                        adapter,
                        "activeStream"
                )
        );

        verify(listener)
                .onConnectionStatusChanged(
                        eq(ConnectionStatus.RECONNECTING),
                        anyString()
                );
    }

    @Test
    void shouldPreserveSnapshotAfterHeartbeatTimeout() {

        monitor.recordActivity(
                Instant.now().minusSeconds(70)
        );

        adapter.checkHeartbeat();

        assertSame(
                originalSnapshot,
                adapter.getLatestSnapshot()
                        .orElseThrow()
        );

        assertEquals(
                GENERATION,
                ReflectionTestUtils.getField(
                        adapter,
                        "connectionGeneration"
                )
        );
    }

    @Test
    void shouldCloseStreamAfterHeartbeatTimeout()
            throws IOException {

        monitor.recordActivity(
                Instant.now().minusSeconds(70)
        );

        adapter.checkHeartbeat();

        verify(stream).close();

        assertFalse(
                monitor.isStarted()
        );
    }

    @Test
    void shouldNotTimeoutBeforeSilenceLimit() {

        monitor.recordActivity(
                Instant.now().minusSeconds(60)
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        verifyNoInteractions(listener);
    }

    // ==================================================
    // RECONNECTION PROTECTION
    // ==================================================

    @Test
    void shouldNotRestoreRaceAvailabilityUsingHeartbeatAlone() {

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.RECONNECTING
        );

        monitor.recordHeartbeat(
                Instant.now()
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertSame(
                originalSnapshot,
                adapter.getLatestSnapshot()
                        .orElseThrow()
        );

        verifyNoInteractions(listener);
    }

    @Test
    void shouldNotRestoreUncertainSessionUsingHeartbeat() {

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.STALE
        );

        monitor.recordHeartbeat(
                Instant.now()
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verifyNoInteractions(listener);
    }

    @Test
    void shouldDetectTimeoutWhileWaitingForRaceData() {

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.RECONNECTING
        );

        monitor.recordActivity(
                Instant.now().minusSeconds(70)
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertNull(
                ReflectionTestUtils.getField(
                        adapter,
                        "activeStream"
                )
        );
    }

    @Test
    void shouldDetectTimeoutWhenSessionIsUncertain() {

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.STALE
        );

        monitor.recordActivity(
                Instant.now().minusSeconds(70)
        );

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertNull(
                ReflectionTestUtils.getField(
                        adapter,
                        "activeStream"
                )
        );
    }

    // ==================================================
    // MANUAL DISCONNECTION
    // ==================================================

    @Test
    void shouldNotReconnectAfterManualDisconnect() {

        adapter.disconnect();

        adapter.checkHeartbeat();

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertFalse(
                monitor.isStarted()
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private LiveRaceSnapshot createSnapshot(
            Instant receivedAt) {

        LiveTimingEntry entry =
                new LiveTimingEntry(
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

        return new LiveRaceSnapshot(
                TimingProviderType.PIXELCOM,
                "pixelcom-session-1",
                "Endurance Race",
                LiveSessionType.ENDURANCE,
                LiveSessionStatus.RUNNING,
                3600000L,
                900000L,
                2700000L,
                null,
                receivedAt,
                List.of(entry)
        );
    }
}