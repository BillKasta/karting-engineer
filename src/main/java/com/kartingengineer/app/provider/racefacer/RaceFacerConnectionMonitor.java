package com.kartingengineer.app.provider.racefacer;

import java.time.Duration;
import java.time.Instant;

import java.util.Objects;

public final class RaceFacerConnectionMonitor {

    public static final Duration CONNECTION_TIMEOUT =
            Duration.ofSeconds(20);

    private State state = State.IDLE;

    private Instant connectionStartedAt;

    private Instant connectedAt;

    private Instant lastDisconnectedAt;

    private Instant lastEventAt;

    private Instant lastValidDataAt;

    // ==================================================
    // CONNECTION STATES
    // ==================================================

    public enum State {

        IDLE,

        CONNECTING,

        CONNECTED,

        DISCONNECTED
    }

    // ==================================================
    // CONNECTION ATTEMPT
    // ==================================================

    public synchronized void startConnection(
            Instant now) {

        Objects.requireNonNull(now);

        state = State.CONNECTING;

        connectionStartedAt = now;

        connectedAt = null;

        lastEventAt = null;
    }

    // ==================================================
    // SUCCESSFUL CONNECTION
    // ==================================================

    public synchronized void recordConnected(
            Instant now) {

        Objects.requireNonNull(now);

        if (state != State.CONNECTING) {

            return;
        }

        if (now.isBefore(connectionStartedAt)) {

            return;
        }

        state = State.CONNECTED;

        connectedAt = now;
    }

    // ==================================================
    // CONNECTION LOSS
    // ==================================================

    public synchronized void recordDisconnected(
            Instant now) {

        Objects.requireNonNull(now);

        if (state != State.CONNECTING

                && state != State.CONNECTED) {

            return;
        }

        if (now.isBefore(connectionStartedAt)) {

            return;
        }

        if (connectedAt != null

                && now.isBefore(connectedAt)) {

            return;
        }

        state = State.DISCONNECTED;

        lastDisconnectedAt = now;
    }

    // ==================================================
    // SOCKET ACTIVITY
    // ==================================================

    public synchronized void recordEvent(
            Instant now) {

        Objects.requireNonNull(now);

        if (state != State.CONNECTED) {

            return;
        }

        if (now.isBefore(connectedAt)) {

            return;
        }

        if (lastEventAt == null

                || now.isAfter(lastEventAt)) {

            lastEventAt = now;
        }
    }

    // ==================================================
    // VALID RACE DATA
    // ==================================================

    public synchronized void recordValidData(
            Instant dataTimestamp) {

        Objects.requireNonNull(dataTimestamp);

        if (state != State.CONNECTED) {

            return;
        }

        if (lastValidDataAt == null

                || dataTimestamp.isAfter(
                lastValidDataAt
        )) {

            lastValidDataAt = dataTimestamp;
        }
    }

    // ==================================================
    // CONNECTION TIMEOUT
    // ==================================================

    public synchronized boolean hasConnectionTimedOut(
            Instant now) {

        if (now == null

                || state != State.CONNECTING

                || connectionStartedAt == null) {

            return false;
        }

        Duration elapsed = Duration.between(
                connectionStartedAt,
                now
        );

        return !elapsed.isNegative()

                && elapsed.compareTo(
                CONNECTION_TIMEOUT
        ) >= 0;
    }

    // ==================================================
    // CONNECTION STATUS
    // ==================================================

    public synchronized boolean isConnected() {

        return state == State.CONNECTED;
    }

    public synchronized boolean isConnecting() {

        return state == State.CONNECTING;
    }

    public synchronized boolean isDisconnected() {

        return state == State.DISCONNECTED;
    }

    // ==================================================
    // GETTERS
    // ==================================================

    public synchronized State getState() {

        return state;
    }

    public synchronized Instant getConnectionStartedAt() {

        return connectionStartedAt;
    }

    public synchronized Instant getConnectedAt() {

        return connectedAt;
    }

    public synchronized Instant getLastDisconnectedAt() {

        return lastDisconnectedAt;
    }

    public synchronized Instant getLastEventAt() {

        return lastEventAt;
    }

    public synchronized Instant getLastValidDataAt() {

        return lastValidDataAt;
    }

    // ==================================================
    // FULL RESET
    // ==================================================

    public synchronized void reset() {

        state = State.IDLE;

        connectionStartedAt = null;

        connectedAt = null;

        lastDisconnectedAt = null;

        lastEventAt = null;

        lastValidDataAt = null;
    }
}