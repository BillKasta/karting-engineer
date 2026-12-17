package com.kartingengineer.app.provider.racefacer;

import java.time.Duration;

public final class RaceFacerReconnectPolicy {

    private static final Duration FIRST_RETRY_DELAY =
            Duration.ofSeconds(5);

    private static final Duration SECOND_RETRY_DELAY =
            Duration.ofSeconds(10);

    private static final Duration THIRD_RETRY_DELAY =
            Duration.ofSeconds(20);

    private static final Duration MAX_RETRY_DELAY =
            Duration.ofSeconds(30);

    private RaceFacerReconnectPolicy() {
    }

    // ==================================================
    // RECONNECTION DELAY
    // ==================================================

    public static Duration getDelay(int attempt) {

        if (attempt <= 0) {

            throw new IllegalArgumentException(
                    "Reconnect attempt must be positive"
            );
        }

        return switch (attempt) {

            case 1 -> FIRST_RETRY_DELAY;

            case 2 -> SECOND_RETRY_DELAY;

            case 3 -> THIRD_RETRY_DELAY;

            default -> MAX_RETRY_DELAY;
        };
    }
}