package com.kartingengineer.app.provider.racefacer;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerReconnectPolicyTest {

    // ==================================================
    // RECONNECTION DELAYS
    // ==================================================

    @Test
    void shouldWaitFiveSecondsBeforeFirstAttempt() {

        assertEquals(
                Duration.ofSeconds(5),
                RaceFacerReconnectPolicy.getDelay(1)
        );
    }

    @Test
    void shouldWaitTenSecondsBeforeSecondAttempt() {

        assertEquals(
                Duration.ofSeconds(10),
                RaceFacerReconnectPolicy.getDelay(2)
        );
    }

    @Test
    void shouldWaitTwentySecondsBeforeThirdAttempt() {

        assertEquals(
                Duration.ofSeconds(20),
                RaceFacerReconnectPolicy.getDelay(3)
        );
    }

    @Test
    void shouldWaitThirtySecondsBeforeFourthAttempt() {

        assertEquals(
                Duration.ofSeconds(30),
                RaceFacerReconnectPolicy.getDelay(4)
        );
    }

    // ==================================================
    // MAXIMUM DELAY
    // ==================================================

    @Test
    void shouldKeepMaximumDelayAfterFourthAttempt() {

        assertEquals(
                Duration.ofSeconds(30),
                RaceFacerReconnectPolicy.getDelay(5)
        );
    }

    @Test
    void shouldKeepMaximumDelayForLargeAttemptNumber() {

        assertEquals(
                Duration.ofSeconds(30),
                RaceFacerReconnectPolicy.getDelay(1000)
        );
    }

    @Test
    void shouldHandleMaximumIntegerAttemptNumber() {

        assertEquals(
                Duration.ofSeconds(30),

                RaceFacerReconnectPolicy.getDelay(
                        Integer.MAX_VALUE
                )
        );
    }

    @Test
    void shouldNeverExceedMaximumDelay() {

        for (int attempt = 1; attempt <= 1000; attempt++) {

            Duration delay =
                    RaceFacerReconnectPolicy.getDelay(
                            attempt
                    );

            assertTrue(
                    delay.compareTo(
                            Duration.ofSeconds(30)
                    ) <= 0
            );
        }
    }

    @Test
    void shouldNeverDecreaseDelay() {

        Duration previousDelay =
                RaceFacerReconnectPolicy.getDelay(1);

        for (int attempt = 2; attempt <= 100; attempt++) {

            Duration currentDelay =
                    RaceFacerReconnectPolicy.getDelay(
                            attempt
                    );

            assertTrue(
                    currentDelay.compareTo(previousDelay) >= 0
            );

            previousDelay = currentDelay;
        }
    }

    // ==================================================
    // INVALID ATTEMPT NUMBERS
    // ==================================================

    @Test
    void shouldRejectZeroAttemptNumber() {

        assertThrows(
                IllegalArgumentException.class,

                () -> RaceFacerReconnectPolicy.getDelay(0)
        );
    }

    @Test
    void shouldRejectNegativeAttemptNumber() {

        assertThrows(
                IllegalArgumentException.class,

                () -> RaceFacerReconnectPolicy.getDelay(-1)
        );
    }

    @Test
    void shouldRejectMinimumIntegerAttemptNumber() {

        assertThrows(
                IllegalArgumentException.class,

                () -> RaceFacerReconnectPolicy.getDelay(
                        Integer.MIN_VALUE
                )
        );
    }
}