package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.common.*;

import io.socket.client.Socket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RaceFacerReconnectIntegrationTest {

    private static final long GENERATION = 2L;

    private static final long ATTEMPT_ID = 1L;

    private static final String SLUG = "sofiakarting";

    private RaceFacerAdapter adapter;

    private RaceFacerConnectionMonitor monitor;

    private RaceFacerTimestampValidator validator;

    private LiveTimingListener listener;

    private Socket socket;

    @BeforeEach
    void setUp() {

        RaceFacerDataParser parser =
                new RaceFacerDataParser(
                        JsonMapper.builder().build()
                );

        adapter = new RaceFacerAdapter(parser);

        listener = mock(LiveTimingListener.class);

        socket = mock(Socket.class);

        monitor = (RaceFacerConnectionMonitor)
                ReflectionTestUtils.getField(
                        adapter,
                        "connectionMonitor"
                );

        validator = (RaceFacerTimestampValidator)
                ReflectionTestUtils.getField(
                        adapter,
                        "timestampValidator"
                );

        assertNotNull(monitor);

        assertNotNull(validator);

        ReflectionTestUtils.setField(
                adapter,
                "connectionGeneration",
                GENERATION
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionAttemptId",
                ATTEMPT_ID
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionRequested",
                true
        );

        ReflectionTestUtils.setField(
                adapter,
                "currentSlug",
                SLUG
        );

        ReflectionTestUtils.setField(
                adapter,
                "listener",
                listener
        );

        ReflectionTestUtils.setField(
                adapter,
                "socket",
                socket
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTED
        );

        monitor.startConnection(
                Instant.now().minusSeconds(10)
        );

        monitor.recordConnected(
                Instant.now().minusSeconds(5)
        );
    }

    @AfterEach
    void tearDown() {

        adapter.disconnect();
    }

    // ==================================================
    // AUTOMATIC RECONNECTION
    // ==================================================

    @Test
    void shouldScheduleReconnectAfterConnectionLoss() {

        scheduleReconnect(ATTEMPT_ID);

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertEquals(
                1,
                adapter.getReconnectAttempt()
        );

        assertTrue(
                adapter.getNextReconnectAt().isPresent()
        );

        assertTrue(
                monitor.isDisconnected()
        );

        verify(listener)
                .onConnectionStatusChanged(
                        eq(ConnectionStatus.RECONNECTING),
                        anyString()
                );
    }

    @Test
    void shouldScheduleFirstRetryAfterFiveSeconds() {

        Instant before = Instant.now();

        scheduleReconnect(ATTEMPT_ID);

        Instant after = Instant.now();

        assertRetryDelay(
                before,
                after,
                5
        );
    }

    @Test
    void shouldIncreaseDelayAfterSecondFailure() {

        scheduleReconnect(ATTEMPT_ID);

        Instant before = Instant.now();

        simulateFailedRetry();

        Instant after = Instant.now();

        assertEquals(
                2,
                adapter.getReconnectAttempt()
        );

        assertRetryDelay(
                before,
                after,
                10
        );
    }

    @Test
    void shouldIncreaseDelayAfterThirdFailure() {

        scheduleReconnect(ATTEMPT_ID);

        simulateFailedRetry();

        Instant before = Instant.now();

        simulateFailedRetry();

        Instant after = Instant.now();

        assertEquals(
                3,
                adapter.getReconnectAttempt()
        );

        assertRetryDelay(
                before,
                after,
                20
        );
    }

    @Test
    void shouldCapRetryDelayAtThirtySeconds() {

        scheduleReconnect(ATTEMPT_ID);

        simulateFailedRetry();

        simulateFailedRetry();

        simulateFailedRetry();

        Instant before = Instant.now();

        simulateFailedRetry();

        Instant after = Instant.now();

        assertEquals(
                5,
                adapter.getReconnectAttempt()
        );

        assertRetryDelay(
                before,
                after,
                30
        );
    }

    // ==================================================
    // CONNECTION IDENTITY
    // ==================================================

    @Test
    void shouldPreserveConnectionGenerationDuringReconnect() {

        scheduleReconnect(ATTEMPT_ID);

        assertEquals(
                GENERATION,
                getGeneration()
        );
    }

    @Test
    void shouldInvalidatePreviousConnectionAttempt() {

        scheduleReconnect(ATTEMPT_ID);

        assertTrue(
                getAttemptId() > ATTEMPT_ID
        );
    }

    @Test
    void shouldIgnoreRepeatedFailureFromOldAttempt() {

        scheduleReconnect(ATTEMPT_ID);

        Instant firstRetry =
                adapter.getNextReconnectAt()
                        .orElseThrow();

        scheduleReconnect(ATTEMPT_ID);

        assertEquals(
                1,
                adapter.getReconnectAttempt()
        );

        assertEquals(
                firstRetry,
                adapter.getNextReconnectAt()
                        .orElseThrow()
        );
    }

    @Test
    void shouldIgnoreFailureFromPreviousGeneration() {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "scheduleReconnect",
                GENERATION - 1,
                ATTEMPT_ID,
                "Old connection failure"
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertEquals(
                0,
                adapter.getReconnectAttempt()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );
    }

    // ==================================================
    // SOCKET CLEANUP
    // ==================================================

    @Test
    void shouldCloseFailedSocketBeforeReconnect() {

        scheduleReconnect(ATTEMPT_ID);

        verify(socket).offAnyIncoming();

        verify(socket).off();

        verify(socket).disconnect();

        assertNull(
                ReflectionTestUtils.getField(
                        adapter,
                        "socket"
                )
        );
    }

    // ==================================================
    // RACE DATA PRESERVATION
    // ==================================================

    @Test
    void shouldPreserveLatestSnapshotDuringReconnect() {

        publishFreshSnapshot(15);

        LiveRaceSnapshot original =
                latestSnapshot();

        scheduleReconnect(ATTEMPT_ID);

        assertSame(
                original,
                latestSnapshot()
        );
    }

    @Test
    void shouldPreserveTimestampValidatorDuringReconnect() {

        publishFreshSnapshot(15);

        Instant originalTimestamp =
                validator.getLastAcceptedTimestamp();

        String originalFingerprint =
                validator.getLastAcceptedFingerprint();

        scheduleReconnect(ATTEMPT_ID);

        assertEquals(
                originalTimestamp,
                validator.getLastAcceptedTimestamp()
        );

        assertEquals(
                originalFingerprint,
                validator.getLastAcceptedFingerprint()
        );
    }

    @Test
    void shouldPreserveLastValidDataTimestamp() {

        publishFreshSnapshot(15);

        Instant original =
                monitor.getLastValidDataAt();

        assertNotNull(original);

        scheduleReconnect(ATTEMPT_ID);

        assertEquals(
                original,
                monitor.getLastValidDataAt()
        );
    }

    @Test
    void shouldPreserveSnapshotCountDuringReconnect() {

        publishFreshSnapshot(15);

        assertEquals(
                1L,
                getSnapshotCount()
        );

        scheduleReconnect(ATTEMPT_ID);

        assertEquals(
                1L,
                getSnapshotCount()
        );
    }

    // ==================================================
    // OLD SOCKET EVENTS
    // ==================================================

    @Test
    void shouldIgnoreEventsFromFailedSocket() {

        publishFreshSnapshot(15);

        LiveRaceSnapshot original =
                latestSnapshot();

        scheduleReconnect(ATTEMPT_ID);

        receive(
                socket,
                createPayload(
                        Instant.now().getEpochSecond(),
                        16
                )
        );

        assertSame(
                original,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    @Test
    void shouldIgnoreOldSocketAfterTransportRestored() {

        publishFreshSnapshot(15);

        LiveRaceSnapshot original =
                latestSnapshot();

        Socket oldSocket = socket;

        scheduleReconnect(ATTEMPT_ID);

        simulateRestoredTransport();

        receive(
                oldSocket,
                createPayload(
                        Instant.now().getEpochSecond(),
                        16
                )
        );

        assertSame(
                original,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );
    }

    // ==================================================
    // RECONNECTION WITH RACE DATA
    // ==================================================

    @Test
    void shouldIgnoreDuplicateDataAfterReconnect() {

        long timestamp =
                Instant.now().getEpochSecond() - 3;

        String payload =
                createPayload(timestamp, 15);

        receive(socket, payload);

        LiveRaceSnapshot original =
                latestSnapshot();

        scheduleReconnect(ATTEMPT_ID);

        simulateRestoredTransport();

        receive(socket, payload);

        assertSame(
                original,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    @Test
    void shouldRestoreConnectedStatusAfterFreshData() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                socket,
                createPayload(now - 3, 15)
        );

        scheduleReconnect(ATTEMPT_ID);

        simulateRestoredTransport();

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        receive(
                socket,
                createPayload(now - 1, 16)
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertEquals(
                16,
                latestSnapshot().entries()
                        .getFirst()
                        .totalLaps()
        );

        assertEquals(
                2L,
                getSnapshotCount()
        );

        verify(listener, times(2))
                .onSnapshot(any());
    }

    @Test
    void shouldRejectOlderDataAfterReconnect() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                socket,
                createPayload(now - 2, 15)
        );

        LiveRaceSnapshot original =
                latestSnapshot();

        scheduleReconnect(ATTEMPT_ID);

        simulateRestoredTransport();

        receive(
                socket,
                createPayload(now - 5, 14)
        );

        assertSame(
                original,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );
    }

    @Test
    void shouldRejectExpiredDataAfterReconnect() {

        publishFreshSnapshot(15);

        LiveRaceSnapshot original =
                latestSnapshot();

        scheduleReconnect(ATTEMPT_ID);

        simulateRestoredTransport();

        receive(
                socket,
                createPayload(
                        Instant.now().getEpochSecond() - 100,
                        16
                )
        );

        assertSame(
                original,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );
    }

    // ==================================================
    // CONNECTION TIMEOUT
    // ==================================================

    @Test
    void shouldScheduleReconnectWhenConnectionTimesOut() {

        monitor.startConnection(
                Instant.now().minusSeconds(25)
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTING
        );

        adapter.monitorDataFreshness();

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertEquals(
                1,
                adapter.getReconnectAttempt()
        );

        assertTrue(
                adapter.getNextReconnectAt().isPresent()
        );
    }

    @Test
    void shouldNotReconnectBeforeConnectionTimeout() {

        monitor.startConnection(
                Instant.now().minusSeconds(2)
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTING
        );

        adapter.monitorDataFreshness();

        assertEquals(
                ConnectionStatus.CONNECTING,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );
    }

    // ==================================================
    // IDLE TRACK PROTECTION
    // ==================================================

    @Test
    void shouldNotReconnectWhenTrackHasNoRaceData() {

        adapter.monitorDataFreshness();

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );

        assertEquals(
                0,
                adapter.getReconnectAttempt()
        );
    }

    @Test
    void shouldNotReconnectOnlyBecauseDataIsStale() {

        receive(
                socket,
                createPayload(
                        Instant.now().getEpochSecond() - 100,
                        15
                )
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        adapter.monitorDataFreshness();

        assertTrue(
                monitor.isConnected()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );

        assertEquals(
                0,
                adapter.getReconnectAttempt()
        );
    }

    // ==================================================
    // MANUAL DISCONNECTION
    // ==================================================

    @Test
    void shouldCancelScheduledReconnectOnManualDisconnect() {

        scheduleReconnect(ATTEMPT_ID);

        adapter.disconnect();

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );

        assertEquals(
                0,
                adapter.getReconnectAttempt()
        );

        assertEquals(
                Boolean.FALSE,
                ReflectionTestUtils.getField(
                        adapter,
                        "connectionRequested"
                )
        );
    }

    @Test
    void shouldClearRaceDataOnManualDisconnect() {

        publishFreshSnapshot(15);

        adapter.disconnect();

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertNull(
                validator.getLastAcceptedTimestamp()
        );

        assertNull(
                validator.getLastAcceptedFingerprint()
        );

        assertNull(
                monitor.getLastValidDataAt()
        );
    }

    @Test
    void shouldIgnoreReconnectAfterManualDisconnect() {

        adapter.disconnect();

        scheduleReconnect(ATTEMPT_ID);

        adapter.monitorDataFreshness();

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private void scheduleReconnect(long attemptId) {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "scheduleReconnect",
                GENERATION,
                attemptId,
                "Simulated connection loss"
        );
    }

    private void simulateFailedRetry() {

        long nextAttemptId =
                getAttemptId() + 1;

        ReflectionTestUtils.setField(
                adapter,
                "connectionAttemptId",
                nextAttemptId
        );

        ReflectionTestUtils.setField(
                adapter,
                "nextReconnectAt",
                null
        );

        monitor.startConnection(
                Instant.now()
        );

        scheduleReconnect(nextAttemptId);
    }

    private void simulateRestoredTransport() {

        socket = mock(Socket.class);

        ReflectionTestUtils.setField(
                adapter,
                "socket",
                socket
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionAttemptId",
                getAttemptId() + 1
        );

        ReflectionTestUtils.setField(
                adapter,
                "nextReconnectAt",
                null
        );

        ReflectionTestUtils.setField(
                adapter,
                "reconnectAttempt",
                0
        );

        monitor.startConnection(
                Instant.now().minusSeconds(2)
        );

        monitor.recordConnected(
                Instant.now()
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.STALE
        );
    }

    private void assertRetryDelay(
            Instant before,
            Instant after,
            long expectedSeconds) {

        Instant scheduled =
                adapter.getNextReconnectAt()
                        .orElseThrow();

        assertFalse(
                scheduled.isBefore(
                        before.plusSeconds(expectedSeconds)
                )
        );

        assertFalse(
                scheduled.isAfter(
                        after.plusSeconds(expectedSeconds)
                )
        );
    }

    private void publishFreshSnapshot(int totalLaps) {

        receive(
                socket,
                createPayload(
                        Instant.now().getEpochSecond() - 2,
                        totalLaps
                )
        );
    }

    private void receive(
            Socket eventSocket,
            String payload) {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processIncomingEvent",
                SLUG,
                GENERATION,
                eventSocket,
                new Object[]{
                        SLUG,
                        payload
                }
        );
    }

    private LiveRaceSnapshot latestSnapshot() {

        return adapter.getLatestSnapshot()
                .orElseThrow();
    }

    private long getGeneration() {

        return (Long) ReflectionTestUtils.getField(
                adapter,
                "connectionGeneration"
        );
    }

    private long getAttemptId() {

        return (Long) ReflectionTestUtils.getField(
                adapter,
                "connectionAttemptId"
        );
    }

    private long getSnapshotCount() {

        return (Long) ReflectionTestUtils.getField(
                adapter,
                "snapshotCount"
        );
    }

    private String createPayload(
            long timestamp,
            int totalLaps) {

        return """
                {
                  "data": {
                    "timestamp": %d,
                    "timestamp_socket": %d,
                    "event_name": "Sr5",
                    "status_string": "in_progress",
                    "is_finished_results": false,
                    "is_endurance": false,
                    "time_left_in_seconds": 600,
                    "runs": [
                      {
                        "id": 29,
                        "name": "Driver One",
                        "team": "Team Alpha",
                        "pos": 1,
                        "kart_number": "13",
                        "total_laps": %d,
                        "last_time_raw": 53000,
                        "best_time_raw": 52000,
                        "in_pit": false
                      }
                    ]
                  }
                }
                """.formatted(
                timestamp,
                Instant.now().getEpochSecond(),
                totalLaps
        );
    }
}