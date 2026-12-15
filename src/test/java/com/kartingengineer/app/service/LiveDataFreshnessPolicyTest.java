package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LiveDataFreshnessPolicyTest {

    private final Instant now =
            Instant.parse("2026-12-09T15:00:00Z");

    @Test
    void shouldUse90SecondsForPixelcom() {

        assertEquals(
                Duration.ofSeconds(90),
                LiveDataFreshnessPolicy.getMaximumDataAge(
                        TimingProviderType.PIXELCOM
                )
        );
    }

    @Test
    void shouldUse10SecondsForRaceFacer() {

        assertEquals(
                Duration.ofSeconds(10),
                LiveDataFreshnessPolicy.getMaximumDataAge(
                        TimingProviderType.RACEFACER
                )
        );
    }

    @Test
    void shouldUse10SecondsForKartTimer() {

        assertEquals(
                Duration.ofSeconds(10),
                LiveDataFreshnessPolicy.getMaximumDataAge(
                        TimingProviderType.KART_TIMER
                )
        );
    }

    @Test
    void shouldAcceptPixelcomDataAfter60Seconds() {

        assertTrue(
                LiveDataFreshnessPolicy.isFresh(
                        TimingProviderType.PIXELCOM,
                        now.minusSeconds(60),
                        now
                )
        );
    }

    @Test
    void shouldAcceptPixelcomDataAt90Seconds() {

        assertTrue(
                LiveDataFreshnessPolicy.isFresh(
                        TimingProviderType.PIXELCOM,
                        now.minusSeconds(90),
                        now
                )
        );
    }

    @Test
    void shouldRejectPixelcomDataAfter90Seconds() {

        assertFalse(
                LiveDataFreshnessPolicy.isFresh(
                        TimingProviderType.PIXELCOM,
                        now.minusSeconds(91),
                        now
                )
        );
    }

    @Test
    void shouldRejectStaleRaceFacerData() {

        assertFalse(
                LiveDataFreshnessPolicy.isFresh(
                        TimingProviderType.RACEFACER,
                        now.minusSeconds(11),
                        now
                )
        );
    }

    @Test
    void shouldRejectMissingTimestamp() {

        assertFalse(
                LiveDataFreshnessPolicy.isFresh(
                        TimingProviderType.PIXELCOM,
                        null,
                        now
                )
        );
    }

    @Test
    void shouldRejectFutureTimestamp() {

        assertFalse(
                LiveDataFreshnessPolicy.isFresh(
                        TimingProviderType.PIXELCOM,
                        now.plusSeconds(5),
                        now
                )
        );
    }

    @Test
    void shouldAcceptFreshPitActionData() {

        assertTrue(
                LiveDataFreshnessPolicy.isFreshForPitAction(
                        now.minusSeconds(5),
                        now
                )
        );
    }

    @Test
    void shouldRejectStalePitActionData() {

        assertFalse(
                LiveDataFreshnessPolicy.isFreshForPitAction(
                        now.minusSeconds(11),
                        now
                )
        );
    }

    @Test
    void shouldAcceptPitActionAtExactLimit() {

        assertTrue(
                LiveDataFreshnessPolicy.isFreshForPitAction(
                        now.minusSeconds(10),
                        now
                )
        );
    }
}