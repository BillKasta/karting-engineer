package com.kartingengineer.app.provider.pixelcom;

import java.time.Duration;
import java.time.Instant;

public class PixelcomHeartbeatMonitor {

    private static final Duration MAX_SILENCE =
            Duration.ofSeconds(65);

    private Instant connectedAt;

    private Instant lastActivityAt;

    private Instant lastHeartbeatAt;

    private Instant lastRaceDataAt;

    public synchronized void start(Instant now) {

        connectedAt = now;

        lastActivityAt = now;

        lastHeartbeatAt = null;

        lastRaceDataAt = null;
    }

    public synchronized void recordActivity(Instant now) {

        lastActivityAt = now;
    }

    public synchronized void recordHeartbeat(Instant now) {

        lastHeartbeatAt = now;

        lastActivityAt = now;
    }

    public synchronized void recordRaceData(Instant now) {

        lastRaceDataAt = now;

        lastActivityAt = now;
    }

    public synchronized boolean isTimedOut(Instant now) {

        if (connectedAt == null
                || lastActivityAt == null
                || now == null) {

            return false;
        }

        Duration silence = Duration.between(
                lastActivityAt,
                now
        );

        return !silence.isNegative()
                && silence.compareTo(MAX_SILENCE) >= 0;
    }

    public synchronized Instant getConnectedAt() {

        return connectedAt;
    }

    public synchronized Instant getLastActivityAt() {

        return lastActivityAt;
    }

    public synchronized Instant getLastHeartbeatAt() {

        return lastHeartbeatAt;
    }

    public synchronized Instant getLastRaceDataAt() {

        return lastRaceDataAt;
    }

    public synchronized boolean isStarted() {

        return connectedAt != null;
    }

    public synchronized void reset() {

        connectedAt = null;

        lastActivityAt = null;

        lastHeartbeatAt = null;

        lastRaceDataAt = null;
    }
}