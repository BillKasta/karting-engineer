package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.LiveRaceSnapshot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerTimestampParsingTest {

    private static final Instant RECEIVED_AT =
            Instant.parse("2026-12-16T10:26:09Z");

    private RaceFacerDataParser parser;

    private static final String ACTIVE_DATA = """
            {
              "data": {
                "timestamp": 1797416768,
                "timestamp_socket": 1797416769,
                "event_name": "Sr5",
                "status_string": "in_progress",
                "time_left_in_seconds": 642,
                "is_finished_results": false,
                "is_endurance": false,
                "runs": [
                  {
                    "id": 29,
                    "name": "Driver One",
                    "team": "Team Alpha",
                    "pos": 1,
                    "kart_number": "13",
                    "total_laps": 5,
                    "last_time_raw": 53000,
                    "best_time_raw": 52000,
                    "in_pit": false
                  },
                  {
                    "id": 30,
                    "name": "Driver Two",
                    "team": "Team Beta",
                    "pos": 2,
                    "kart_number": "14",
                    "total_laps": 5,
                    "last_time_raw": 54000,
                    "best_time_raw": 53000,
                    "in_pit": false
                  }
                ]
              }
            }
            """;

    @BeforeEach
    void setUp() {

        parser = new RaceFacerDataParser(
                JsonMapper.builder().build()
        );
    }

    // ==================================================
    // TIMESTAMP EXTRACTION
    // ==================================================

    @Test
    void shouldParseDataTimestamp() {

        RaceFacerDataParser.ProviderTimestamps timestamps =
                parser.parseTimestamps(ACTIVE_DATA);

        assertEquals(
                Instant.parse("2026-12-16T10:26:08Z"),
                timestamps.dataTimestamp()
        );
    }

    @Test
    void shouldParseSocketTimestamp() {

        RaceFacerDataParser.ProviderTimestamps timestamps =
                parser.parseTimestamps(ACTIVE_DATA);

        assertEquals(
                Instant.parse("2026-12-16T10:26:09Z"),
                timestamps.socketTimestamp()
        );
    }

    @Test
    void shouldHandleMissingDataTimestamp() {

        String json = """
                {
                  "data": {
                    "timestamp_socket": 1797416769
                  }
                }
                """;

        RaceFacerDataParser.ProviderTimestamps timestamps =
                parser.parseTimestamps(json);

        assertNull(timestamps.dataTimestamp());

        assertNotNull(timestamps.socketTimestamp());
    }

    @Test
    void shouldHandleMissingSocketTimestamp() {

        String json = """
                {
                  "data": {
                    "timestamp": 1797416768
                  }
                }
                """;

        RaceFacerDataParser.ProviderTimestamps timestamps =
                parser.parseTimestamps(json);

        assertNotNull(timestamps.dataTimestamp());

        assertNull(timestamps.socketTimestamp());
    }

    @Test
    void shouldHandleInvalidTimestamp() {

        String json = """
                {
                  "data": {
                    "timestamp": "invalid",
                    "timestamp_socket": -100
                  }
                }
                """;

        RaceFacerDataParser.ProviderTimestamps timestamps =
                parser.parseTimestamps(json);

        assertNull(timestamps.dataTimestamp());

        assertNull(timestamps.socketTimestamp());
    }

    @Test
    void shouldHandleZeroAndOverflowTimestamps() {

        String json = """
                {
                  "data": {
                    "timestamp": 0,
                    "timestamp_socket": 9223372036854775807
                  }
                }
                """;

        RaceFacerDataParser.ProviderTimestamps timestamps =
                parser.parseTimestamps(json);

        assertNull(timestamps.dataTimestamp());

        assertNull(timestamps.socketTimestamp());
    }

    @Test
    void shouldParseTimestampRepresentedAsString() {

        String json = """
                {
                  "data": {
                    "timestamp": "1797416768"
                  }
                }
                """;

        assertEquals(
                Instant.ofEpochSecond(1797416768L),
                parser.parseTimestamps(json)
                        .dataTimestamp()
        );
    }

    @Test
    void shouldRejectMissingDataObject() {

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parseTimestamps("{}")
        );
    }

    // ==================================================
    // FINGERPRINT
    // ==================================================

    @Test
    void shouldGenerateSameFingerprintForSameSnapshot() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        assertEquals(
                parser.createFingerprint(snapshot),
                parser.createFingerprint(snapshot)
        );
    }

    @Test
    void shouldIgnoreReceptionTimestampInFingerprint() {

        LiveRaceSnapshot first =
                parseSnapshot(
                        ACTIVE_DATA,
                        RECEIVED_AT
                );

        LiveRaceSnapshot second =
                parseSnapshot(
                        ACTIVE_DATA,
                        RECEIVED_AT.plusSeconds(5)
                );

        assertEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldIgnoreSocketTimestampInFingerprint() {

        String updatedJson = ACTIVE_DATA.replace(
                "1797416769",
                "1797416770"
        );

        LiveRaceSnapshot first =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot second =
                parseSnapshot(updatedJson, RECEIVED_AT);

        assertEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldIgnoreDataTimestampInFingerprint() {

        String updatedJson = ACTIVE_DATA.replace(
                "1797416768",
                "1797416770"
        );

        LiveRaceSnapshot first =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot second =
                parseSnapshot(updatedJson, RECEIVED_AT);

        assertEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldDetectNewLapInFingerprint() {

        String updatedJson = ACTIVE_DATA.replace(
                "\"total_laps\": 5",
                "\"total_laps\": 6"
        );

        LiveRaceSnapshot first =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot second =
                parseSnapshot(updatedJson, RECEIVED_AT);

        assertNotEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldDetectChangedLapTimeInFingerprint() {

        String updatedJson = ACTIVE_DATA.replace(
                "\"last_time_raw\": 53000",
                "\"last_time_raw\": 54001"
        );

        LiveRaceSnapshot first =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot second =
                parseSnapshot(updatedJson, RECEIVED_AT);

        assertNotEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldDetectChangedRemainingTimeInFingerprint() {

        String updatedJson = ACTIVE_DATA.replace(
                "\"time_left_in_seconds\": 642",
                "\"time_left_in_seconds\": 630"
        );

        LiveRaceSnapshot first =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot second =
                parseSnapshot(updatedJson, RECEIVED_AT);

        assertNotEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldDetectChangedSessionInFingerprint() {

        String updatedJson = ACTIVE_DATA.replace(
                "\"event_name\": \"Sr5\"",
                "\"event_name\": \"Sr5 2\""
        );

        LiveRaceSnapshot first =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot second =
                parseSnapshot(updatedJson, RECEIVED_AT);

        assertNotEquals(
                parser.createFingerprint(first),
                parser.createFingerprint(second)
        );
    }

    @Test
    void shouldIgnoreParticipantArrayOrderInFingerprint() {

        LiveRaceSnapshot original =
                parseSnapshot(ACTIVE_DATA, RECEIVED_AT);

        LiveRaceSnapshot reordered =
                new LiveRaceSnapshot(
                        original.providerType(),
                        original.sessionId(),
                        original.sessionName(),
                        original.sessionType(),
                        original.sessionStatus(),
                        original.durationMillis(),
                        original.elapsedTimeMillis(),
                        original.remainingTimeMillis(),
                        original.remainingLaps(),
                        original.receivedAt(),
                        original.entries().reversed()
                );

        assertEquals(
                parser.createFingerprint(original),
                parser.createFingerprint(reordered)
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private LiveRaceSnapshot parseSnapshot(
            String json,
            Instant receivedAt) {

        return parser.parse(
                json,
                receivedAt
        ).orElseThrow();
    }
}