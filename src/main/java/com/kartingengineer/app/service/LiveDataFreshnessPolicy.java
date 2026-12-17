package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.common.TimingProviderType;

import java.time.Duration;
import java.time.Instant;

public final class LiveDataFreshnessPolicy {

    private static final Duration DEFAULT_MAX_AGE =
            Duration.ofSeconds(10);

    private static final Duration PIXELCOM_MAX_AGE =
            Duration.ofSeconds(90);

    private static final Duration RACEFACER_MAX_AGE =
            Duration.ofSeconds(60);

    private static final Duration PIT_ACTION_MAX_AGE =
            Duration.ofSeconds(10);

    private LiveDataFreshnessPolicy() {
    }

    public static Duration getMaximumDataAge(
            TimingProviderType providerType) {

        if (providerType == TimingProviderType.PIXELCOM) {

            return PIXELCOM_MAX_AGE;
        }

        if (providerType == TimingProviderType.RACEFACER) {

            return RACEFACER_MAX_AGE;
        }

        return DEFAULT_MAX_AGE;
    }

    public static boolean isFresh(
            TimingProviderType providerType,
            Instant receivedAt) {

        return isWithinAge(
                receivedAt,
                Instant.now(),
                getMaximumDataAge(providerType)
        );
    }

    public static boolean isFresh(
            TimingProviderType providerType,
            Instant receivedAt,
            Instant now) {

        return isWithinAge(
                receivedAt,
                now,
                getMaximumDataAge(providerType)
        );
    }

    public static boolean isFreshForPitAction(
            Instant receivedAt) {

        return isWithinAge(
                receivedAt,
                Instant.now(),
                PIT_ACTION_MAX_AGE
        );
    }

    public static boolean isFreshForPitAction(
            Instant receivedAt,
            Instant now) {

        return isWithinAge(
                receivedAt,
                now,
                PIT_ACTION_MAX_AGE
        );
    }

    private static boolean isWithinAge(
            Instant receivedAt,
            Instant now,
            Duration maximumAge) {

        if (receivedAt == null || now == null) {

            return false;
        }

        Duration age = Duration.between(
                receivedAt,
                now
        );

        return !age.isNegative()
                && age.compareTo(maximumAge) <= 0;
    }
}