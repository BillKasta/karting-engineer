package com.kartingengineer.app.provider.karttimer;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class KartTimerDataParserTest {

    private final KartTimerDataParser parser =
            new KartTimerDataParser(
                    JsonMapper.builder().build()
            );

    private static final String SAMPLE_JSON = """
            {
                "headinfo": {
                    "id": "1166599",
                    "number": "2",
                    "mode": "Race",
                    "len": "10 Min",
                    "time": "10:00",
                    "percent": 0,
                    "state": "running"
                },
                "results": [],
                "message": {
                    "noDrivers": "No Drivers"
                }
            }
            """;

    @Test
    void shouldParseSessionId() {

        KartTimerDataParser.RaceInformation information =
                parser.parse(SAMPLE_JSON);

        assertEquals(
                "1166599",
                information.sessionId()
        );
    }

    @Test
    void shouldParseSessionNumberAndMode() {

        KartTimerDataParser.RaceInformation information =
                parser.parse(SAMPLE_JSON);

        assertEquals(
                "2",
                information.sessionNumber()
        );

        assertEquals(
                "Race",
                information.mode()
        );
    }

    @Test
    void shouldParseTimeInformation() {

        KartTimerDataParser.RaceInformation information =
                parser.parse(SAMPLE_JSON);

        assertEquals(
                "10 Min",
                information.lengthText()
        );

        assertEquals(
                "10:00",
                information.timeText()
        );
    }

    @Test
    void shouldParseRaceState() {

        KartTimerDataParser.RaceInformation information =
                parser.parse(SAMPLE_JSON);

        assertEquals(
                "running",
                information.state()
        );

        assertEquals(
                0,
                information.percentage()
        );
    }

    @Test
    void shouldHandleEmptyResults() {

        KartTimerDataParser.RaceInformation information =
                parser.parse(SAMPLE_JSON);

        assertEquals(
                0,
                information.participantCount()
        );

        assertFalse(
                information.hasParticipants()
        );

        assertEquals(
                "No Drivers",
                information.noDriversMessage()
        );
    }

    @Test
    void shouldRemoveUtf8Bom() {

        String response =
                "\uFEFF\r\n" + SAMPLE_JSON;

        KartTimerDataParser.RaceInformation information =
                parser.parse(response);

        assertEquals(
                "1166599",
                information.sessionId()
        );
    }

    @Test
    void shouldHandleLeadingWhitespace() {

        String response =
                "\r\n   " + SAMPLE_JSON;

        KartTimerDataParser.RaceInformation information =
                parser.parse(response);

        assertEquals(
                "1166599",
                information.sessionId()
        );
    }

    @Test
    void shouldRejectMissingHeadinfo() {

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(
                        """
                        {
                            "results": []
                        }
                        """
                )
        );
    }

    @Test
    void shouldRejectMissingResults() {

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(
                        """
                        {
                            "headinfo": {}
                        }
                        """
                )
        );
    }

    @Test
    void shouldRejectEmptyResponse() {

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(" ")
        );
    }

    @Test
    void shouldCountResultEntries() {

        String json = """
                {
                    "headinfo": {},
                    "results": [
                        {},
                        {},
                        {}
                    ]
                }
                """;

        KartTimerDataParser.RaceInformation information =
                parser.parse(json);

        assertEquals(
                3,
                information.participantCount()
        );

        assertTrue(
                information.hasParticipants()
        );
    }

    @Test
    void shouldRejectInvalidPercentage() {

        String json = """
                {
                    "headinfo": {
                        "percent": 150
                    },
                    "results": []
                }
                """;

        KartTimerDataParser.RaceInformation information =
                parser.parse(json);

        assertNull(
                information.percentage()
        );
    }
}