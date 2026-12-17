package com.kartingengineer.app.provider.racefacer;

import java.time.Duration;
import java.time.Instant;

import java.util.Objects;

public final class RaceFacerTimestampValidator {

    public static final Duration MAX_DATA_AGE =
            Duration.ofSeconds(60);

    public static final Duration MAX_FUTURE_OFFSET =
            Duration.ofSeconds(5);

    private Instant lastAcceptedTimestamp;

    private String lastAcceptedFingerprint;

    // ==================================================
    // VALIDATION RESULTS
    // ==================================================

    public enum ValidationResult {

        ACCEPTED,

        MISSING_TIMESTAMP,

        INVALID_PAYLOAD,

        STALE,

        FUTURE_TIMESTAMP,

        OUT_OF_ORDER,

        DUPLICATE,

        SAME_TIMESTAMP_CONFLICT
    }

    // ==================================================
    // TIMESTAMP VALIDATION
    // ==================================================

    public synchronized ValidationResult validate(
            Instant dataTimestamp,
            Instant receivedAt,
            String fingerprint) {

        if (receivedAt == null

                || fingerprint == null

                || fingerprint.isBlank()) {

            return ValidationResult.INVALID_PAYLOAD;
        }

        if (dataTimestamp == null) {

            return ValidationResult.MISSING_TIMESTAMP;
        }

        Duration age = Duration.between(
                dataTimestamp,
                receivedAt
        );

        // Reject timestamps too far in the future.

        if (age.compareTo(
                MAX_FUTURE_OFFSET.negated()
        ) < 0) {

            return ValidationResult.FUTURE_TIMESTAMP;
        }

        // Reject expired race data.

        if (age.compareTo(MAX_DATA_AGE) > 0) {

            return ValidationResult.STALE;
        }

        // Compare with the last accepted update.

        if (lastAcceptedTimestamp != null) {

            if (dataTimestamp.isBefore(
                    lastAcceptedTimestamp
            )) {

                return ValidationResult.OUT_OF_ORDER;
            }

            if (dataTimestamp.equals(
                    lastAcceptedTimestamp
            )) {

                if (Objects.equals(
                        fingerprint,
                        lastAcceptedFingerprint
                )) {

                    return ValidationResult.DUPLICATE;
                }

                return ValidationResult
                        .SAME_TIMESTAMP_CONFLICT;
            }
        }

        return ValidationResult.ACCEPTED;
    }

    // ==================================================
    // ACCEPT VALID UPDATE
    // ==================================================

    public synchronized ValidationResult accept(
            Instant dataTimestamp,
            Instant receivedAt,
            String fingerprint) {

        ValidationResult result = validate(
                dataTimestamp,
                receivedAt,
                fingerprint
        );

        if (result == ValidationResult.ACCEPTED) {

            lastAcceptedTimestamp = dataTimestamp;

            lastAcceptedFingerprint = fingerprint;
        }

        return result;
    }

    // ==================================================
    // DATA FRESHNESS
    // ==================================================

    public synchronized boolean hasFreshData(
            Instant now) {

        if (now == null
                || lastAcceptedTimestamp == null) {

            return false;
        }

        Duration age = Duration.between(
                lastAcceptedTimestamp,
                now
        );

        return age.compareTo(
                MAX_FUTURE_OFFSET.negated()
        ) >= 0

                && age.compareTo(
                MAX_DATA_AGE
        ) <= 0;
    }

    // ==================================================
    // EFFECTIVE DATA TIMESTAMP
    // ==================================================

    public static Instant effectiveDataTimestamp(
            Instant dataTimestamp,
            Instant receivedAt) {

        if (dataTimestamp == null
                || receivedAt == null) {

            throw new IllegalArgumentException(
                    "Both timestamps are required"
            );
        }

        /*
         * A small future offset may be caused
         * by clock differences.
         *
         * Never expose an effective data timestamp
         * later than the actual reception time.
         */

        return dataTimestamp.isAfter(receivedAt)

                ? receivedAt

                : dataTimestamp;
    }

    // ==================================================
    // GETTERS
    // ==================================================

    public synchronized Instant getLastAcceptedTimestamp() {

        return lastAcceptedTimestamp;
    }

    public synchronized String getLastAcceptedFingerprint() {

        return lastAcceptedFingerprint;
    }

    // ==================================================
    // RESET
    // ==================================================

    public synchronized void reset() {

        lastAcceptedTimestamp = null;

        lastAcceptedFingerprint = null;
    }
}