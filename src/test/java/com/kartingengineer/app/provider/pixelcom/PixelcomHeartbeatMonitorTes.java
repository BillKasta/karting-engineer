package com.kartingengineer.app.provider.pixelcom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class PixelcomHeartbeatMonitorTest {

    private PixelcomHeartbeatMonitor monitor;

    private final Instant start =
            Instant.parse("2026-12-15T12:00:00Z");

    @BeforeEach
    void setUp() {

        monitor = new PixelcomHeartbeatMonitor();
    }

    @Test
    void shouldNotTimeoutBeforeConnection() {

        assertFalse(
                monitor.isTimedOut(start)
        );
    }

    @Test
    void shouldStartMonitoring() {

        monitor.start(start);

        assertTrue(monitor.isStarted());

        assertEquals(
                start,
                monitor.getLastActivityAt()
        );
    }

    @Test
    void shouldNotTimeoutAfter20Seconds() {

        monitor.start(start);

        assertFalse(
                monitor.isTimedOut(
                        start.plusSeconds(20)
                )
        );
    }

    @Test
    void shouldNotTimeoutAfter64Seconds() {

        monitor.start(start);

        assertFalse(
                monitor.isTimedOut(
                        start.plusSeconds(64)
                )
        );
    }

    @Test
    void shouldTimeoutAfter65Seconds() {

        monitor.start(start);

        assertTrue(
                monitor.isTimedOut(
                        start.plusSeconds(65)
                )
        );
    }

    @Test
    void shouldRemainActiveAfterHeartbeat() {

        monitor.start(start);

        monitor.recordHeartbeat(
                start.plusSeconds(40)
        );

        assertFalse(
                monitor.isTimedOut(
                        start.plusSeconds(90)
                )
        );
    }

    @Test
    void shouldTimeoutAfterLastHeartbeat() {

        monitor.start(start);

        monitor.recordHeartbeat(
                start.plusSeconds(20)
        );

        assertTrue(
                monitor.isTimedOut(
                        start.plusSeconds(85)
                )
        );
    }

    @Test
    void shouldRemainActiveAfterRaceData() {

        monitor.start(start);

        monitor.recordRaceData(
                start.plusSeconds(60)
        );

        assertFalse(
                monitor.isTimedOut(
                        start.plusSeconds(100)
                )
        );
    }

    @Test
    void heartbeatShouldNotChangeRaceDataTimestamp() {

        monitor.start(start);

        monitor.recordRaceData(
                start.plusSeconds(10)
        );

        monitor.recordHeartbeat(
                start.plusSeconds(30)
        );

        assertEquals(
                start.plusSeconds(10),
                monitor.getLastRaceDataAt()
        );

        assertEquals(
                start.plusSeconds(30),
                monitor.getLastHeartbeatAt()
        );
    }

    @Test
    void raceDataShouldNotChangeHeartbeatTimestamp() {

        monitor.start(start);

        monitor.recordHeartbeat(
                start.plusSeconds(20)
        );

        monitor.recordRaceData(
                start.plusSeconds(30)
        );

        assertEquals(
                start.plusSeconds(20),
                monitor.getLastHeartbeatAt()
        );
    }

    @Test
    void shouldRecordStreamActivity() {

        monitor.start(start);

        monitor.recordActivity(
                start.plusSeconds(30)
        );

        assertEquals(
                start.plusSeconds(30),
                monitor.getLastActivityAt()
        );

        assertNull(monitor.getLastHeartbeatAt());

        assertNull(monitor.getLastRaceDataAt());
    }

    @Test
    void shouldResetMonitoring() {

        monitor.start(start);

        monitor.recordHeartbeat(
                start.plusSeconds(20)
        );

        monitor.recordRaceData(
                start.plusSeconds(30)
        );

        monitor.reset();

        assertFalse(monitor.isStarted());

        assertNull(monitor.getConnectedAt());

        assertNull(monitor.getLastActivityAt());

        assertNull(monitor.getLastHeartbeatAt());

        assertNull(monitor.getLastRaceDataAt());
    }
}