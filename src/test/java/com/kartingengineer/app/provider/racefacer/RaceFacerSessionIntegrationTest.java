package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.common.*;

import io.socket.client.Socket;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RaceFacerSessionIntegrationTest {

    private static final String SLUG =
            "sofiakarting";

    private static final long GENERATION = 1L;

    private RaceFacerAdapter adapter;

    private LiveTimingListener listener;

    private Socket socket;

    private long baseTime;

    @BeforeEach
    void setUp() {

        RaceFacerDataParser parser =
                new RaceFacerDataParser(
                        JsonMapper.builder().build()
                );

        adapter = new RaceFacerAdapter(parser);

        listener = mock(LiveTimingListener.class);

        socket = mock(Socket.class);

        baseTime =
                Instant.now().getEpochSecond() - 15;

        ReflectionTestUtils.setField(
                adapter,
                "connectionGeneration",
                GENERATION
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionAttemptId",
                1L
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
    }

    @AfterEach
    void tearDown() {

        adapter.disconnect();
    }

    // ==================================================
    // PAYLOAD GENERATION
    // ==================================================

    private String createPayload(
            long timestamp,
            String name,
            String status,
            int remainingSeconds,
            int firstLaps,
            int secondLaps,
            int thirdLaps) {

        return """
                {
                  "data": {
                    "timestamp": %d,
                    "timestamp_socket": %d,
                    "event_name": "%s",
                    "status_string": "%s",
                    "is_finished_results": %s,
                    "is_endurance": true,
                    "time_left_in_seconds": %d,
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
                      },
                      {
                        "id": 30,
                        "name": "Driver Two",
                        "team": "Team Beta",
                        "pos": 2,
                        "kart_number": "14",
                        "total_laps": %d,
                        "last_time_raw": 53100,
                        "best_time_raw": 52100,
                        "in_pit": false
                      },
                      {
                        "id": 31,
                        "name": "Driver Three",
                        "team": "Team Gamma",
                        "pos": 3,
                        "kart_number": "15",
                        "total_laps": %d,
                        "last_time_raw": 53200,
                        "best_time_raw": 52200,
                        "in_pit": false
                      }
                    ]
                  }
                }
                """.formatted(

                timestamp,

                Instant.now().getEpochSecond(),

                name,

                status,

                "finished".equals(status),

                remainingSeconds,

                firstLaps,

                secondLaps,

                thirdLaps
        );
    }

    private void receive(String payload) {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processIncomingEvent",
                SLUG,
                GENERATION,
                socket,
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

    private LiveRaceSnapshot initializeRace() {

        receive(
                createPayload(
                        baseTime,
                        "Endurance Race",
                        "in_progress",
                        600,
                        15,
                        14,
                        14
                )
        );

        return latestSnapshot();
    }

    private void receiveCandidate() {

        receive(
                createPayload(
                        baseTime + 2,
                        "Endurance Race",
                        "in_progress",
                        1200,
                        0,
                        0,
                        0
                )
        );
    }

    private void confirmCandidate() {

        receive(
                createPayload(
                        baseTime + 4,
                        "Endurance Race",
                        "in_progress",
                        1198,
                        1,
                        0,
                        0
                )
        );
    }

    private RaceFacerSessionTracker getTracker() {

        return (RaceFacerSessionTracker)
                ReflectionTestUtils.getField(
                        adapter,
                        "sessionTracker"
                );
    }

    // ==================================================
    // INITIAL SESSION
    // ==================================================

    @Test
    void shouldPublishGeneratedSessionId() {

        LiveRaceSnapshot first = initializeRace();

        assertNotNull(first.sessionId());

        assertTrue(
                first.sessionId().startsWith("racefacer-")
        );

        assertEquals(
                getTracker().getSessionId(),
                first.sessionId()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    // ==================================================
    // SAME SESSION
    // ==================================================

    @Test
    void shouldPreserveSessionIdDuringNormalProgress() {

        LiveRaceSnapshot first = initializeRace();

        receive(
                createPayload(
                        baseTime + 2,
                        "Endurance Race",
                        "in_progress",
                        598,
                        16,
                        14,
                        14
                )
        );

        assertEquals(
                first.sessionId(),
                latestSnapshot().sessionId()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        verify(listener, times(2))
                .onSnapshot(any());
    }

    // ==================================================
    // SESSION UNCERTAINTY
    // ==================================================

    @Test
    void shouldBecomeStaleWhenSessionIsUncertain() {

        LiveRaceSnapshot first = initializeRace();

        receiveCandidate();

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        assertSame(
                first,
                latestSnapshot()
        );

        assertEquals(
                first.sessionId(),
                getTracker().getSessionId()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    @Test
    void shouldNotPublishUnconfirmedCandidate() {

        LiveRaceSnapshot first = initializeRace();

        receiveCandidate();

        receive(
                createPayload(
                        baseTime + 4,
                        "Endurance Race",
                        "in_progress",
                        1200,
                        0,
                        0,
                        0
                )
        );

        assertSame(
                first,
                latestSnapshot()
        );

        assertTrue(
                getTracker().hasPendingCandidate()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    // ==================================================
    // CONFIRMED SESSION CHANGE
    // ==================================================

    @Test
    void shouldPublishNewSessionAfterConfirmation() {

        LiveRaceSnapshot first = initializeRace();

        receiveCandidate();

        confirmCandidate();

        LiveRaceSnapshot next = latestSnapshot();

        assertNotEquals(
                first.sessionId(),
                next.sessionId()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertFalse(
                getTracker().hasPendingCandidate()
        );

        verify(listener, times(2))
                .onSnapshot(any());
    }

    @Test
    void shouldPreserveConnectionGenerationForNewSession() {

        initializeRace();

        receiveCandidate();

        confirmCandidate();

        assertEquals(
                GENERATION,
                ReflectionTestUtils.getField(
                        adapter,
                        "connectionGeneration"
                )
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
    // FALSE CANDIDATE
    // ==================================================

    @Test
    void shouldRestoreOldSessionAfterFalseCandidate() {

        LiveRaceSnapshot first = initializeRace();

        receiveCandidate();

        receive(
                createPayload(
                        baseTime + 4,
                        "Endurance Race",
                        "in_progress",
                        596,
                        16,
                        15,
                        14
                )
        );

        assertEquals(
                first.sessionId(),
                latestSnapshot().sessionId()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertFalse(
                getTracker().hasPendingCandidate()
        );

        verify(listener, times(2))
                .onSnapshot(any());
    }

    // ==================================================
    // TIMESTAMP VALIDATION
    // ==================================================

    @Test
    void shouldNotConfirmSessionUsingDuplicateTimestamp() {

        LiveRaceSnapshot first = initializeRace();

        receiveCandidate();

        receive(
                createPayload(
                        baseTime + 2,
                        "Endurance Race",
                        "in_progress",
                        1198,
                        1,
                        0,
                        0
                )
        );

        assertSame(
                first,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    // ==================================================
    // AUTOMATIC RECONNECTION
    // ==================================================

    @Test
    void shouldPreserveSessionTrackerDuringReconnect() {

        LiveRaceSnapshot first = initializeRace();

        ReflectionTestUtils.invokeMethod(
                adapter,
                "scheduleReconnect",
                GENERATION,
                1L,
                "Test connection loss"
        );

        assertEquals(
                ConnectionStatus.RECONNECTING,
                adapter.getConnectionStatus()
        );

        assertEquals(
                first.sessionId(),
                getTracker().getSessionId()
        );

        assertSame(
                first,
                latestSnapshot()
        );

        socket = mock(Socket.class);

        ReflectionTestUtils.setField(
                adapter,
                "socket",
                socket
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.STALE
        );

        receive(
                createPayload(
                        baseTime + 4,
                        "Endurance Race",
                        "in_progress",
                        596,
                        16,
                        15,
                        15
                )
        );

        assertEquals(
                first.sessionId(),
                latestSnapshot().sessionId()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );
    }

    // ==================================================
    // MANUAL DISCONNECTION
    // ==================================================

    @Test
    void shouldResetSessionTrackerOnManualDisconnect() {

        initializeRace();

        receiveCandidate();

        adapter.disconnect();

        assertNull(
                getTracker().getSessionId()
        );

        assertFalse(
                getTracker().hasPendingCandidate()
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                adapter.getConnectionStatus()
        );
    }
}