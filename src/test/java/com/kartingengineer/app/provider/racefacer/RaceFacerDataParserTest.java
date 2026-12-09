package com.kartingengineer.app.provider.racefacer;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class RaceFacerDataParserTest {

    private final RaceFacerDataParser parser =
            new RaceFacerDataParser(
                    JsonMapper.builder().build()
            );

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
                parser.parseLiveData(
                        LIVE_DATA_JSON
                );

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
                parser.parseLiveData(
                        LIVE_DATA_JSON
                );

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

        assertNull(
                data.remainingTimeMillis()
        );
    }
}