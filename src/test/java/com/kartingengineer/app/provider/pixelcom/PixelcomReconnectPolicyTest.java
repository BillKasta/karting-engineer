package com.kartingengineer.app.provider.pixelcom;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class PixelcomReconnectPolicyTest {

    @Test
    void firstAttemptShouldWaitFiveSeconds() {

        assertEquals(
                Duration.ofSeconds(5),
                PixelcomReconnectPolicy.getDelay(1)
        );
    }

    @Test
    void secondAttemptShouldWaitTenSeconds() {

        assertEquals(
                Duration.ofSeconds(10),
                PixelcomReconnectPolicy.getDelay(2)
        );
    }

    @Test
    void thirdAttemptShouldWaitTwentySeconds() {

        assertEquals(
                Duration.ofSeconds(20),
                PixelcomReconnectPolicy.getDelay(3)
        );
    }

    @Test
    void fourthAttemptShouldWaitThirtySeconds() {

        assertEquals(
                Duration.ofSeconds(30),
                PixelcomReconnectPolicy.getDelay(4)
        );
    }

    @Test
    void laterAttemptsShouldNotExceedThirtySeconds() {

        assertEquals(
                Duration.ofSeconds(30),
                PixelcomReconnectPolicy.getDelay(100)
        );
    }

    @Test
    void shouldHandleVeryLargeAttemptNumber() {

        assertEquals(
                Duration.ofSeconds(30),
                PixelcomReconnectPolicy.getDelay(
                        Integer.MAX_VALUE
                )
        );
    }

    @Test
    void shouldRejectZeroAttempt() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PixelcomReconnectPolicy.getDelay(0)
        );
    }

    @Test
    void shouldRejectNegativeAttempt() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PixelcomReconnectPolicy.getDelay(-1)
        );
    }
}