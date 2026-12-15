package com.kartingengineer.app.provider.pixelcom;

import java.time.Duration;

public final class PixelcomReconnectPolicy {

    private static final long INITIAL_DELAY_SECONDS = 5;

    private static final long MAX_DELAY_SECONDS = 30;

    private PixelcomReconnectPolicy() {
    }

    public static Duration getDelay(int attempt) {

        if (attempt < 1) {

            throw new IllegalArgumentException(
                    "Reconnect attempt must be positive"
            );
        }

        long delay = INITIAL_DELAY_SECONDS;

        for (int i = 1; i < attempt; i++) {

            delay = Math.min(
                    delay * 2,
                    MAX_DELAY_SECONDS
            );

            if (delay == MAX_DELAY_SECONDS) {

                break;
            }
        }

        return Duration.ofSeconds(delay);
    }
}