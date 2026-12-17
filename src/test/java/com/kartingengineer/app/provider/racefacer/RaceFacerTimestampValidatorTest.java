package com.kartingengineer.app.provider.racefacer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

import static com.kartingengineer.app.provider.racefacer
        .RaceFacerTimestampValidator.ValidationResult.*;

class RaceFacerTimestampValidatorTest {

    private static final Instant NOW =
            Instant.parse("2026-12-16T10:16:31Z");

    private RaceFacerTimestampValidator validator;

    @BeforeEach
    void setUp() {

        validator = new RaceFacerTimestampValidator();
    }

    // ==================================================
    // VALID TIMESTAMPS
    // ==================================================

    @Test
    void shouldAcceptFreshData() {

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.minusSeconds(2),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldAcceptTimestampEqualToReception() {

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW,
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldAcceptDataAtMaximumAge() {

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.minusSeconds(60),
                        NOW,
                        "payload-1"
                )
        );
    }

    // ==================================================
    // STALE DATA
    // ==================================================

    @Test
    void shouldRejectDataOlderThanMaximumAge() {

        assertEquals(
                STALE,
                validator.accept(
                        NOW.minusSeconds(61),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectDataOneMillisecondOverMaximumAge() {

        assertEquals(
                STALE,
                validator.accept(
                        NOW.minusSeconds(60)
                                .minusMillis(1),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectOldSofiaKartingSnapshot() {

        /*
         * Actual diagnostic result:
         *
         * timestamp:
         * 2026-12-16T09:59:37Z
         *
         * receivedAt:
         * 2026-12-16T10:16:31.679471200Z
         */

        Instant sourceTimestamp =
                Instant.parse(
                        "2026-12-16T09:59:37Z"
                );

        Instant receivedAt =
                Instant.parse(
                        "2026-12-16T10:16:31.679471200Z"
                );

        assertEquals(
                STALE,
                validator.accept(
                        sourceTimestamp,
                        receivedAt,
                        "sofia-old-session"
                )
        );

        assertNull(
                validator.getLastAcceptedTimestamp()
        );
    }

    // ==================================================
    // FUTURE TIMESTAMPS
    // ==================================================

    @Test
    void shouldAcceptSmallFutureOffset() {

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.plusSeconds(2),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldAcceptMaximumFutureOffset() {

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.plusSeconds(5),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectExcessiveFutureOffset() {

        assertEquals(
                FUTURE_TIMESTAMP,
                validator.accept(
                        NOW.plusSeconds(6),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectFutureOffsetOneMillisecondOverLimit() {

        assertEquals(
                FUTURE_TIMESTAMP,
                validator.accept(
                        NOW.plusSeconds(5)
                                .plusMillis(1),
                        NOW,
                        "payload-1"
                )
        );
    }

    // ==================================================
    // MISSING OR INVALID DATA
    // ==================================================

    @Test
    void shouldRejectMissingTimestamp() {

        assertEquals(
                MISSING_TIMESTAMP,
                validator.accept(
                        null,
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectMissingReceptionTimestamp() {

        assertEquals(
                INVALID_PAYLOAD,
                validator.accept(
                        NOW,
                        null,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectMissingFingerprint() {

        assertEquals(
                INVALID_PAYLOAD,
                validator.accept(
                        NOW,
                        NOW,
                        null
                )
        );
    }

    @Test
    void shouldRejectBlankFingerprint() {

        assertEquals(
                INVALID_PAYLOAD,
                validator.accept(
                        NOW,
                        NOW,
                        "   "
                )
        );
    }

    // ==================================================
    // TIMESTAMP ORDER
    // ==================================================

    @Test
    void shouldAcceptNewerTimestamp() {

        validator.accept(
                NOW.minusSeconds(10),
                NOW,
                "payload-1"
        );

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.minusSeconds(5),
                        NOW,
                        "payload-2"
                )
        );

        assertEquals(
                NOW.minusSeconds(5),
                validator.getLastAcceptedTimestamp()
        );
    }

    @Test
    void shouldRejectOlderTimestamp() {

        validator.accept(
                NOW.minusSeconds(5),
                NOW,
                "payload-1"
        );

        assertEquals(
                OUT_OF_ORDER,
                validator.accept(
                        NOW.minusSeconds(10),
                        NOW,
                        "payload-2"
                )
        );
    }

    @Test
    void shouldPreserveTimestampAfterOutOfOrderUpdate() {

        Instant acceptedTimestamp =
                NOW.minusSeconds(5);

        validator.accept(
                acceptedTimestamp,
                NOW,
                "payload-1"
        );

        validator.accept(
                NOW.minusSeconds(10),
                NOW,
                "payload-2"
        );

        assertEquals(
                acceptedTimestamp,
                validator.getLastAcceptedTimestamp()
        );

        assertEquals(
                "payload-1",
                validator.getLastAcceptedFingerprint()
        );
    }

    // ==================================================
    // DUPLICATE DETECTION
    // ==================================================

    @Test
    void shouldRejectDuplicateUpdate() {

        validator.accept(
                NOW.minusSeconds(2),
                NOW,
                "payload-1"
        );

        assertEquals(
                DUPLICATE,
                validator.accept(
                        NOW.minusSeconds(2),
                        NOW.plusSeconds(1),
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectConflictingPayloadAtSameTimestamp() {

        validator.accept(
                NOW.minusSeconds(2),
                NOW,
                "payload-1"
        );

        assertEquals(
                SAME_TIMESTAMP_CONFLICT,
                validator.accept(
                        NOW.minusSeconds(2),
                        NOW.plusSeconds(1),
                        "payload-2"
                )
        );
    }

    @Test
    void shouldAcceptNewerTimestampWithSameFingerprint() {

        validator.accept(
                NOW.minusSeconds(5),
                NOW,
                "payload-1"
        );

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.minusSeconds(2),
                        NOW,
                        "payload-1"
                )
        );
    }

    @Test
    void shouldRejectDuplicateWhenDataHasExpired() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        assertEquals(
                STALE,
                validator.accept(
                        NOW,
                        NOW.plusSeconds(61),
                        "payload-1"
                )
        );
    }

    // ==================================================
    // VALIDATION WITHOUT STATE CHANGES
    // ==================================================

    @Test
    void shouldNotModifyStateDuringValidation() {

        assertEquals(
                ACCEPTED,
                validator.validate(
                        NOW,
                        NOW,
                        "payload-1"
                )
        );

        assertNull(
                validator.getLastAcceptedTimestamp()
        );

        assertNull(
                validator.getLastAcceptedFingerprint()
        );
    }

    @Test
    void shouldNotModifyStateAfterInvalidUpdate() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        assertEquals(
                FUTURE_TIMESTAMP,
                validator.accept(
                        NOW.plusSeconds(100),
                        NOW,
                        "payload-2"
                )
        );

        assertEquals(
                NOW,
                validator.getLastAcceptedTimestamp()
        );

        assertEquals(
                "payload-1",
                validator.getLastAcceptedFingerprint()
        );
    }

    // ==================================================
    // DATA FRESHNESS
    // ==================================================

    @Test
    void shouldReportNoFreshDataBeforeFirstUpdate() {

        assertFalse(
                validator.hasFreshData(NOW)
        );
    }

    @Test
    void shouldReportFreshDataAfterAcceptedUpdate() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        assertTrue(
                validator.hasFreshData(
                        NOW.plusSeconds(30)
                )
        );
    }

    @Test
    void shouldReportFreshDataAtMaximumAge() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        assertTrue(
                validator.hasFreshData(
                        NOW.plusSeconds(60)
                )
        );
    }

    @Test
    void shouldReportExpiredDataAfterMaximumAge() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        assertFalse(
                validator.hasFreshData(
                        NOW.plusSeconds(61)
                )
        );
    }

    @Test
    void shouldNotRefreshDataAgeAfterDuplicate() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        validator.accept(
                NOW,
                NOW.plusSeconds(50),
                "payload-1"
        );

        assertFalse(
                validator.hasFreshData(
                        NOW.plusSeconds(61)
                )
        );
    }

    @Test
    void shouldNotRefreshDataAgeAfterRejectedUpdate() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        validator.accept(
                NOW.plusSeconds(100),
                NOW.plusSeconds(50),
                "payload-2"
        );

        assertFalse(
                validator.hasFreshData(
                        NOW.plusSeconds(61)
                )
        );
    }

    // ==================================================
    // EFFECTIVE TIMESTAMPS
    // ==================================================

    @Test
    void shouldPreserveOriginalAgeOfDelayedData() {

        Instant sourceTimestamp =
                NOW.minusSeconds(40);

        assertEquals(
                sourceTimestamp,
                RaceFacerTimestampValidator
                        .effectiveDataTimestamp(
                                sourceTimestamp,
                                NOW
                        )
        );
    }

    @Test
    void shouldClampFutureTimestampToReceptionTime() {

        assertEquals(
                NOW,
                RaceFacerTimestampValidator
                        .effectiveDataTimestamp(
                                NOW.plusSeconds(3),
                                NOW
                        )
        );
    }

    @Test
    void shouldRejectMissingEffectiveTimestampArguments() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RaceFacerTimestampValidator
                        .effectiveDataTimestamp(
                                null,
                                NOW
                        )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> RaceFacerTimestampValidator
                        .effectiveDataTimestamp(
                                NOW,
                                null
                        )
        );
    }

    // ==================================================
    // RESET
    // ==================================================

    @Test
    void shouldClearStateAfterReset() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        validator.reset();

        assertNull(
                validator.getLastAcceptedTimestamp()
        );

        assertNull(
                validator.getLastAcceptedFingerprint()
        );

        assertFalse(
                validator.hasFreshData(NOW)
        );
    }

    @Test
    void shouldAcceptNewConnectionDataAfterReset() {

        validator.accept(
                NOW,
                NOW,
                "payload-1"
        );

        validator.reset();

        assertEquals(
                ACCEPTED,
                validator.accept(
                        NOW.minusSeconds(10),
                        NOW,
                        "payload-2"
                )
        );
    }
}