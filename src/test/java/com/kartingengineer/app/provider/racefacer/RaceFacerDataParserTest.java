package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerDataParserTest {

    private RaceFacerDataParser parser;

    private static final Instant RECEIVED_AT =
            Instant.parse("2026-12-15T15:13:58Z");

    private static final String SETTINGS_JSON = """
            {
                "data": {
                    "number_of_sectors": 0,
                    "has_endurances": true,
                    "has_logo": false,
                    "track_name": "Kart Planet",
                    "track_location": "Prague, Czech Republic",
                    "track_length": 600,
                    "track_turns": 19,
                    "disable_details": false
                }
            }
            """;

    private static final String LIVE_DATA_JSON = """
            {
                "data": {
                    "timestamp_socket": 1796654065,
                    "time_left_in_seconds": 0
                },
                "race_predictor_data": []
            }
            """;

    private static final String ACTIVE_SESSION = """
            {
              "data": {
                "type": "session",
                "status_string": "in_progress",
                "is_finished_results": false,
                "event_name": "Junior",
                "is_endurance": false,
                "time_left_in_seconds": 766,
                "timestamp_socket": 1797347638,
                "runs": [
                  {
                    "id": 1028710,
                    "pos": 1,
                    "name": "Driver One",
                    "team": "Driver One",
                    "kart": "J6",
                    "kart_number": "6",
                    "total_laps": 4,
                    "last_time_raw": 57600,
                    "best_time_raw": 57600,
                    "gap": "-",
                    "int": "-",
                    "int_raw": null,
                    "in_pit": false
                  },
                  {
                    "id": 1028708,
                    "pos": 2,
                    "name": "Driver Two",
                    "team": "Driver Two",
                    "kart": "J14",
                    "kart_number": "14",
                    "total_laps": 4,
                    "last_time_raw": 58284,
                    "best_time_raw": 58284,
                    "gap": "+0.684",
                    "int": "+0.684",
                    "int_raw": 684,
                    "in_pit": false
                  },
                  {
                    "id": 1028711,
                    "pos": 3,
                    "name": "Driver Three",
                    "team": "Driver Three",
                    "kart": "J8",
                    "kart_number": "8",
                    "total_laps": 4,
                    "last_time_raw": 61380,
                    "best_time_raw": 61380,
                    "gap": "+3.780",
                    "int": "+3.096",
                    "int_raw": 3096,
                    "in_pit": false
                  }
                ]
              },
              "race_predictor_data": []
            }
            """;

    @BeforeEach
    void setUp() {

        parser = new RaceFacerDataParser(
                JsonMapper.builder().build()
        );
    }

    private LiveRaceSnapshot parseSnapshot(
            String json) {

        return parser.parse(
                json,
                RECEIVED_AT
        ).orElseThrow();
    }

    // ==================================================
    // ORIGINAL TESTS
    // ==================================================

    @Test
    void shouldParseTrackName() {

        RaceFacerDataParser.TrackSettings settings =
                parser.parseSettings(SETTINGS_JSON);

        assertEquals(
                "Kart Planet",
                settings.trackName()
        );
    }

    @Test
    void shouldParseTrackLocation() {

        RaceFacerDataParser.TrackSettings settings =
                parser.parseSettings(SETTINGS_JSON);

        assertEquals(
                "Prague, Czech Republic",
                settings.trackLocation()
        );
    }

    @Test
    void shouldParseTrackLength() {

        RaceFacerDataParser.TrackSettings settings =
                parser.parseSettings(SETTINGS_JSON);

        assertEquals(
                600,
                settings.trackLengthMeters()
        );
    }

    @Test
    void shouldParseEnduranceSupport() {

        RaceFacerDataParser.TrackSettings settings =
                parser.parseSettings(SETTINGS_JSON);

        assertTrue(settings.hasEndurances());

        assertEquals(
                0,
                settings.numberOfSectors()
        );
    }

    @Test
    void shouldParseRemainingTime() {

        RaceFacerDataParser.InitialLiveData data =
                parser.parseLiveData(LIVE_DATA_JSON);

        assertEquals(
                0L,
                data.remainingTimeMillis()
        );
    }

    @Test
    void shouldConvertSecondsToMilliseconds() {

        String json = """
                {
                    "data": {
                        "time_left_in_seconds": 125
                    }
                }
                """;

        RaceFacerDataParser.InitialLiveData data =
                parser.parseLiveData(json);

        assertEquals(
                125000L,
                data.remainingTimeMillis()
        );
    }

    @Test
    void shouldParseServerTimestamp() {

        RaceFacerDataParser.InitialLiveData data =
                parser.parseLiveData(LIVE_DATA_JSON);

        assertEquals(
                Instant.ofEpochSecond(1796654065L),
                data.serverTime()
        );
    }

    @Test
    void shouldHandleMissingSettings() {

        RaceFacerDataParser.TrackSettings settings =
                parser.parseSettings(
                        """
                        {
                            "data": {}
                        }
                        """
                );

        assertNull(settings.trackName());
        assertNull(settings.trackLocation());
        assertNull(settings.trackLengthMeters());
        assertNull(settings.hasEndurances());
    }

    @Test
    void shouldRejectMissingDataObject() {

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parseSettings("{}")
        );
    }

    @Test
    void shouldHandleNegativeRemainingTime() {

        String json = """
                {
                    "data": {
                        "time_left_in_seconds": -1
                    }
                }
                """;

        RaceFacerDataParser.InitialLiveData data =
                parser.parseLiveData(json);

        assertNull(data.remainingTimeMillis());
    }

    // ==================================================
    // TRACK SETTINGS
    // ==================================================

    @Test
    void shouldParseTrackSettings() {

        String json = """
                {
                  "data": {
                    "track_name": "Sofia Karting Ring",
                    "track_location": "Sofia, Bulgaria",
                    "track_length": 630,
                    "number_of_sectors": 2,
                    "has_endurances": true
                  }
                }
                """;

        RaceFacerDataParser.TrackSettings settings =
                parser.parseSettings(json);

        assertEquals(
                "Sofia Karting Ring",
                settings.trackName()
        );

        assertEquals(
                "Sofia, Bulgaria",
                settings.trackLocation()
        );

        assertEquals(
                630,
                settings.trackLengthMeters()
        );

        assertEquals(
                2,
                settings.numberOfSectors()
        );

        assertTrue(settings.hasEndurances());
    }

    // ==================================================
    // INITIAL LIVE DATA
    // ==================================================

    @Test
    void shouldParseInitialLiveData() {

        RaceFacerDataParser.InitialLiveData data =
                parser.parseLiveData(ACTIVE_SESSION);

        assertEquals(
                766000L,
                data.remainingTimeMillis()
        );

        assertEquals(
                Instant.ofEpochSecond(1797347638L),
                data.serverTime()
        );
    }

    // ==================================================
    // COMPLETE RACE SNAPSHOT
    // ==================================================

    @Test
    void shouldParseActiveRaceSnapshot() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_SESSION);

        assertEquals(
                TimingProviderType.RACEFACER,
                snapshot.providerType()
        );

        assertEquals(
                "Junior",
                snapshot.sessionName()
        );

        assertEquals(
                LiveSessionStatus.RUNNING,
                snapshot.sessionStatus()
        );

        assertEquals(
                766000L,
                snapshot.remainingTimeMillis()
        );

        assertEquals(
                RECEIVED_AT,
                snapshot.receivedAt()
        );

        assertEquals(
                3,
                snapshot.entries().size()
        );
    }

    @Test
    void shouldParseParticipantIdentity() {

        LiveTimingEntry entry =
                parseSnapshot(ACTIVE_SESSION)
                        .entries()
                        .getFirst();

        assertEquals(
                "1028710",
                entry.participantId()
        );

        assertEquals(
                "Driver One",
                entry.teamName()
        );

        assertEquals(
                "Driver One",
                entry.driverName()
        );
    }

    @Test
    void shouldParseParticipantPositions() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_SESSION);

        assertEquals(
                1,
                snapshot.entries().get(0).position()
        );

        assertEquals(
                2,
                snapshot.entries().get(1).position()
        );

        assertEquals(
                3,
                snapshot.entries().get(2).position()
        );
    }

    @Test
    void shouldParseNumericKartNumbers() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_SESSION);

        assertEquals(
                6,
                snapshot.entries().get(0).kartNumber()
        );

        assertEquals(
                14,
                snapshot.entries().get(1).kartNumber()
        );

        assertEquals(
                8,
                snapshot.entries().get(2).kartNumber()
        );
    }

    @Test
    void shouldParseTotalLaps() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_SESSION);

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            assertEquals(
                    4,
                    entry.totalLaps()
            );
        }
    }

    @Test
    void shouldParseRawLapTimes() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_SESSION);

        assertEquals(
                57600L,
                snapshot.entries()
                        .get(0)
                        .lastLapMillis()
        );

        assertEquals(
                58284L,
                snapshot.entries()
                        .get(1)
                        .bestLapMillis()
        );

        assertEquals(
                61380L,
                snapshot.entries()
                        .get(2)
                        .lastLapMillis()
        );
    }

    @Test
    void shouldParseGapAndInterval() {

        LiveTimingEntry entry =
                parseSnapshot(ACTIVE_SESSION)
                        .entries()
                        .get(1);

        assertEquals(
                "+0.684",
                entry.gap().displayText()
        );

        assertEquals(
                "+0.684",
                entry.interval().displayText()
        );

        assertEquals(
                684L,
                entry.interval().milliseconds()
        );
    }

    @Test
    void shouldParseMissingLeaderGap() {

        LiveTimingEntry leader =
                parseSnapshot(ACTIVE_SESSION)
                        .entries()
                        .getFirst();

        assertNull(
                leader.gap().displayText()
        );

        assertNull(
                leader.gap().milliseconds()
        );

        assertNull(
                leader.interval().milliseconds()
        );
    }

    // ==================================================
    // PIT STATUS
    // ==================================================

    @Test
    void shouldParseParticipantOutsidePit() {

        LiveTimingEntry entry =
                parseSnapshot(ACTIVE_SESSION)
                        .entries()
                        .getFirst();

        assertEquals(
                Boolean.FALSE,
                entry.inPit()
        );
    }

    @Test
    void shouldParseParticipantInsidePit() {

        String json = ACTIVE_SESSION.replace(
                "\"in_pit\": false",
                "\"in_pit\": true"
        );

        LiveTimingEntry entry =
                parseSnapshot(json)
                        .entries()
                        .getFirst();

        assertEquals(
                Boolean.TRUE,
                entry.inPit()
        );
    }

    // ==================================================
    // SESSION TYPE
    // ==================================================

    @Test
    void shouldRecognizeEnduranceSession() {

        String json = ACTIVE_SESSION.replace(
                "\"is_endurance\": false",
                "\"is_endurance\": true"
        );

        assertEquals(
                LiveSessionType.ENDURANCE,
                parseSnapshot(json).sessionType()
        );
    }

    @Test
    void shouldNotInventNonEnduranceSessionType() {

        assertEquals(
                LiveSessionType.UNKNOWN,
                parseSnapshot(ACTIVE_SESSION)
                        .sessionType()
        );
    }

    // ==================================================
    // SESSION STATUS
    // ==================================================

    @Test
    void shouldRecognizeFinishedSession() {

        String json = ACTIVE_SESSION.replace(
                "\"is_finished_results\": false",
                "\"is_finished_results\": true"
        );

        assertEquals(
                LiveSessionStatus.FINISHED,
                parseSnapshot(json).sessionStatus()
        );
    }

    @Test
    void shouldRecognizePausedSession() {

        String json = ACTIVE_SESSION.replace(
                "\"status_string\": \"in_progress\"",
                "\"status_string\": \"paused\""
        );

        assertEquals(
                LiveSessionStatus.PAUSED,
                parseSnapshot(json).sessionStatus()
        );
    }

    @Test
    void shouldRecognizeWaitingSession() {

        String json = ACTIVE_SESSION.replace(
                "\"status_string\": \"in_progress\"",
                "\"status_string\": \"waiting\""
        );

        assertEquals(
                LiveSessionStatus.WAITING,
                parseSnapshot(json).sessionStatus()
        );
    }

    @Test
    void shouldHandleUnknownSessionStatus() {

        String json = ACTIVE_SESSION.replace(
                "\"status_string\": \"in_progress\"",
                "\"status_string\": \"unrecognized\""
        );

        assertEquals(
                LiveSessionStatus.UNKNOWN,
                parseSnapshot(json).sessionStatus()
        );
    }

    // ==================================================
    // INACTIVE SESSION
    // ==================================================

    @Test
    void shouldIgnoreInactiveTrackWithoutRuns() {

        String json = """
                {
                  "data": {
                    "timestamp_socket": 1797347470,
                    "time_left_in_seconds": 0
                  },
                  "race_predictor_data": []
                }
                """;

        assertTrue(
                parser.parse(json).isEmpty()
        );
    }

    @Test
    void shouldIgnoreEmptyRuns() {

        String json = """
                {
                  "data": {
                    "runs": []
                  }
                }
                """;

        assertTrue(
                parser.parse(json).isEmpty()
        );
    }

    // ==================================================
    // INVALID PARTICIPANTS
    // ==================================================

    @Test
    void shouldRejectMissingParticipantId() {

        String json = """
                {
                  "data": {
                    "runs": [
                      {
                        "name": "Driver One",
                        "kart_number": "6"
                      }
                    ]
                  }
                }
                """;

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(json)
        );
    }

    @Test
    void shouldRejectDuplicateParticipantIds() {

        String json = """
                {
                  "data": {
                    "runs": [
                      {
                        "id": 100,
                        "kart_number": "6"
                      },
                      {
                        "id": 100,
                        "kart_number": "14"
                      }
                    ]
                  }
                }
                """;

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(json)
        );
    }

    // ==================================================
    // INVALID NUMERIC DATA
    // ==================================================

    @Test
    void shouldHandleInvalidNumericValues() {

        String json = """
                {
                  "data": {
                    "runs": [
                      {
                        "id": 100,
                        "pos": 0,
                        "kart_number": "J6",
                        "total_laps": -1,
                        "last_time_raw": 0,
                        "best_time_raw": -100
                      }
                    ]
                  }
                }
                """;

        LiveTimingEntry entry =
                parseSnapshot(json)
                        .entries()
                        .getFirst();

        assertNull(entry.position());
        assertNull(entry.kartNumber());
        assertNull(entry.totalLaps());
        assertNull(entry.lastLapMillis());
        assertNull(entry.bestLapMillis());
    }

    @Test
    void shouldRejectRemainingTimeOverflow() {

        String json = """
                {
                  "data": {
                    "time_left_in_seconds": 9223372036854775807,
                    "runs": [
                      {
                        "id": 100
                      }
                    ]
                  }
                }
                """;

        assertNull(
                parseSnapshot(json)
                        .remainingTimeMillis()
        );
    }

    // ==================================================
    // UNKNOWN VALUES
    // ==================================================

    @Test
    void shouldNotInventUnverifiedTimingData() {

        LiveRaceSnapshot snapshot =
                parseSnapshot(ACTIVE_SESSION);

        assertNull(snapshot.sessionId());
        assertNull(snapshot.durationMillis());
        assertNull(snapshot.elapsedTimeMillis());
        assertNull(snapshot.remainingLaps());

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            assertNull(
                    entry.lastLapTimestamp()
            );
        }
    }
}