package com.kartingengineer.app.provider.racefacer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerConnectionMonitorTest {

    private static final Instant NOW =
            Instant.parse("2026-12-16T10:00:00Z");

    private RaceFacerConnectionMonitor monitor;

    @BeforeEach
    void setUp() {

        monitor = new RaceFacerConnectionMonitor();
    }

    // ==================================================
    // INITIAL STATE
    // ==================================================

    @Test
    void shouldStartInIdleState() {

        assertEquals(
                RaceFacerConnectionMonitor.State.IDLE,
                monitor.getState()
        );

        assertFalse(monitor.isConnected());

        assertFalse(monitor.isConnecting());

        assertFalse(monitor.isDisconnected());
    }

    // ==================================================
    // CONNECTION ATTEMPTS
    // ==================================================

    @Test
    void shouldRecordConnectionAttempt() {

        monitor.startConnection(NOW);

        assertTrue(monitor.isConnecting());

        assertEquals(
                NOW,
                monitor.getConnectionStartedAt()
        );
    }

    @Test
    void shouldRecordSuccessfulConnection() {

        monitor.startConnection(NOW);

        monitor.recordConnected(
                NOW.plusSeconds(2)
        );

        assertTrue(monitor.isConnected());

        assertFalse(monitor.isConnecting());

        assertEquals(
                NOW.plusSeconds(2),
                monitor.getConnectedAt()
        );
    }

    @Test
    void shouldIgnoreConnectionWithoutAttempt() {

        monitor.recordConnected(NOW);

        assertFalse(monitor.isConnected());

        assertEquals(
                RaceFacerConnectionMonitor.State.IDLE,
                monitor.getState()
        );
    }

    @Test
    void shouldIgnoreConnectionBeforeAttemptStarted() {

        monitor.startConnection(NOW);

        monitor.recordConnected(
                NOW.minusSeconds(1)
        );

        assertTrue(monitor.isConnecting());

        assertNull(monitor.getConnectedAt());
    }

    // ==================================================
    // CONNECTION TIMEOUT
    // ==================================================

    @Test
    void shouldNotTimeoutBeforeLimit() {

        monitor.startConnection(NOW);

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(19)
                )
        );
    }

    @Test
    void shouldTimeoutAtTwentySeconds() {

        monitor.startConnection(NOW);

        assertTrue(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(20)
                )
        );
    }

    @Test
    void shouldTimeoutAfterLimit() {

        monitor.startConnection(NOW);

        assertTrue(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(30)
                )
        );
    }

    @Test
    void shouldNotTimeoutAfterSuccessfulConnection() {

        monitor.startConnection(NOW);

        monitor.recordConnected(
                NOW.plusSeconds(1)
        );

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(100)
                )
        );
    }

    @Test
    void shouldNotTimeoutWhileIdle() {

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(100)
                )
        );
    }

    @Test
    void shouldNotTimeoutWithEarlierClockValue() {

        monitor.startConnection(NOW);

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.minusSeconds(1)
                )
        );
    }

    // ==================================================
    // DISCONNECTION
    // ==================================================

    @Test
    void shouldRecordDisconnectedSocket() {

        connect();

        Instant disconnectedAt =
                NOW.plusSeconds(30);

        monitor.recordDisconnected(
                disconnectedAt
        );

        assertTrue(monitor.isDisconnected());

        assertFalse(monitor.isConnected());

        assertEquals(
                disconnectedAt,
                monitor.getLastDisconnectedAt()
        );
    }

    @Test
    void shouldRecordFailedConnectionAttempt() {

        monitor.startConnection(NOW);

        monitor.recordDisconnected(
                NOW.plusSeconds(5)
        );

        assertTrue(monitor.isDisconnected());
    }

    @Test
    void shouldIgnoreRepeatedDisconnection() {

        connect();

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.recordDisconnected(
                NOW.plusSeconds(20)
        );

        assertEquals(
                NOW.plusSeconds(10),
                monitor.getLastDisconnectedAt()
        );
    }

    @Test
    void shouldIgnoreDisconnectionBeforeConnectionStarted() {

        connect();

        monitor.recordDisconnected(
                NOW.minusSeconds(1)
        );

        assertTrue(monitor.isConnected());
    }

    // ==================================================
    // SOCKET EVENTS
    // ==================================================

    @Test
    void shouldRecordSocketActivity() {

        connect();

        monitor.recordEvent(
                NOW.plusSeconds(10)
        );

        assertEquals(
                NOW.plusSeconds(10),
                monitor.getLastEventAt()
        );
    }

    @Test
    void shouldIgnoreEventsWhileDisconnected() {

        connect();

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.recordEvent(
                NOW.plusSeconds(15)
        );

        assertNull(monitor.getLastEventAt());
    }

    @Test
    void shouldIgnoreOlderSocketEvent() {

        connect();

        monitor.recordEvent(
                NOW.plusSeconds(10)
        );

        monitor.recordEvent(
                NOW.plusSeconds(5)
        );

        assertEquals(
                NOW.plusSeconds(10),
                monitor.getLastEventAt()
        );
    }

    // ==================================================
    // VALID RACE DATA
    // ==================================================

    @Test
    void shouldRecordValidRaceData() {

        connect();

        monitor.recordValidData(
                NOW.plusSeconds(5)
        );

        assertEquals(
                NOW.plusSeconds(5),
                monitor.getLastValidDataAt()
        );
    }

    @Test
    void shouldNotRefreshValidDataFromSocketActivity() {

        connect();

        monitor.recordValidData(
                NOW.plusSeconds(5)
        );

        monitor.recordEvent(
                NOW.plusSeconds(30)
        );

        assertEquals(
                NOW.plusSeconds(5),
                monitor.getLastValidDataAt()
        );

        assertEquals(
                NOW.plusSeconds(30),
                monitor.getLastEventAt()
        );
    }

    @Test
    void shouldIgnoreOlderValidDataTimestamp() {

        connect();

        monitor.recordValidData(
                NOW.plusSeconds(10)
        );

        monitor.recordValidData(
                NOW.plusSeconds(5)
        );

        assertEquals(
                NOW.plusSeconds(10),
                monitor.getLastValidDataAt()
        );
    }

    @Test
    void shouldIgnoreValidDataWhileDisconnected() {

        connect();

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.recordValidData(
                NOW.plusSeconds(15)
        );

        assertNull(
                monitor.getLastValidDataAt()
        );
    }

    @Test
    void shouldKeepSocketConnectedWithoutRaceData() {

        connect();

        assertTrue(monitor.isConnected());

        assertNull(
                monitor.getLastValidDataAt()
        );

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(300)
                )
        );
    }

    // ==================================================
    // RECONNECTION
    // ==================================================

    @Test
    void shouldPreserveValidDataDuringReconnect() {

        connect();

        monitor.recordValidData(
                NOW.plusSeconds(5)
        );

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.startConnection(
                NOW.plusSeconds(15)
        );

        assertTrue(monitor.isConnecting());

        assertEquals(
                NOW.plusSeconds(5),
                monitor.getLastValidDataAt()
        );

        monitor.recordConnected(
                NOW.plusSeconds(17)
        );

        assertTrue(monitor.isConnected());

        assertEquals(
                NOW.plusSeconds(5),
                monitor.getLastValidDataAt()
        );
    }

    @Test
    void shouldStartNewTimeoutOnReconnect() {

        connect();

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.startConnection(
                NOW.plusSeconds(15)
        );

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(25)
                )
        );

        assertTrue(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(35)
                )
        );
    }

    @Test
    void shouldClearPreviousSocketActivityOnReconnect() {

        connect();

        monitor.recordEvent(
                NOW.plusSeconds(5)
        );

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.startConnection(
                NOW.plusSeconds(15)
        );

        assertNull(monitor.getLastEventAt());

        assertNull(monitor.getConnectedAt());

        assertTrue(monitor.isConnecting());
    }

    // ==================================================
    // MANUAL RESET
    // ==================================================

    @Test
    void shouldClearAllStateOnReset() {

        connect();

        monitor.recordEvent(
                NOW.plusSeconds(5)
        );

        monitor.recordValidData(
                NOW.plusSeconds(6)
        );

        monitor.recordDisconnected(
                NOW.plusSeconds(10)
        );

        monitor.reset();

        assertEquals(
                RaceFacerConnectionMonitor.State.IDLE,
                monitor.getState()
        );

        assertNull(monitor.getConnectionStartedAt());

        assertNull(monitor.getConnectedAt());

        assertNull(monitor.getLastDisconnectedAt());

        assertNull(monitor.getLastEventAt());

        assertNull(monitor.getLastValidDataAt());

        assertFalse(
                monitor.hasConnectionTimedOut(
                        NOW.plusSeconds(100)
                )
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private void connect() {

        monitor.startConnection(NOW);

        monitor.recordConnected(
                NOW.plusSeconds(1)
        );
    }
}