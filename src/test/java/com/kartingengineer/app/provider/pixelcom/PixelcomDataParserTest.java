package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class PixelcomDataParserTest {

    private final PixelcomDataParser parser =
            new PixelcomDataParser(
                    JsonMapper.builder().build()
            );

    private static final String SAMPLE_JSON = """
            {
                "Header": "aa58005",
                "CommandType": 3,
                "RaceName": "Test Karting Session",
                "RaceType": "Time",
                "RemainingTime": 46217,
                "ElapsedTime": 553783,
                "RemainingLaps": -1,
                "DriversCount": 2,
                "DriverList": [
                    {
                        "IK": 29,
                        "P": 1,
                        "KN": 13,
                        "L": 6,
                        "DN": "Team Alpha",
                        "LT": "01:17.920",
                        "BT": "01:13.604",
                        "D": "-",
                        "G": "-"
                    },
                    {
                        "IK": 30,
                        "P": 2,
                        "KN": 17,
                        "L": 6,
                        "DN": "Team Beta",
                        "LT": "01:18.034",
                        "BT": "01:13.748",
                        "D": "00.144",
                        "G": "00.144"
                    }
                ]
            }
            """;

    @Test
    void shouldParseLapTimes() {

        assertEquals(
                77920L,
                PixelcomTimeParser.parseLapMillis(
                        "01:17.920"
                )
        );

        assertEquals(
                53561L,
                PixelcomTimeParser.parseLapMillis(
                        "00:53.561"
                )
        );
    }

    @Test
    void shouldParseShortTimeDifferences() {

        assertEquals(
                144L,
                PixelcomTimeParser.parseMillis(
                        "00.144"
                )
        );

        assertEquals(
                63162L,
                PixelcomTimeParser.parseMillis(
                        "01:03.162"
                )
        );
    }

    @Test
    void shouldHandleMissingTimes() {

        assertNull(
                PixelcomTimeParser.parseMillis("-")
        );

        assertNull(
                PixelcomTimeParser.parseMillis("")
        );

        assertNull(
                PixelcomTimeParser.parseMillis(null)
        );

        assertNull(
                PixelcomTimeParser.parseLapMillis(
                        "00:00.000"
                )
        );
    }

    @Test
    void shouldRejectInvalidTimeFormats() {

        assertNull(
                PixelcomTimeParser.parseMillis("invalid")
        );

        assertNull(
                PixelcomTimeParser.parseMillis(
                        "01:75.123"
                )
        );
    }

    @Test
    void shouldParseRaceInformation() {

        LiveRaceSnapshot snapshot =
                parser.parse(SAMPLE_JSON).orElseThrow();

        assertEquals(
                TimingProviderType.PIXELCOM,
                snapshot.providerType()
        );

        assertEquals(
                "Test Karting Session",
                snapshot.sessionName()
        );

        assertEquals(
                600000L,
                snapshot.durationMillis()
        );

        assertEquals(
                553783L,
                snapshot.elapsedTimeMillis()
        );

        assertEquals(
                46217L,
                snapshot.remainingTimeMillis()
        );

        assertNull(snapshot.remainingLaps());

        assertEquals(
                2,
                snapshot.participantCount()
        );
    }

    @Test
    void shouldParseDriverInformation() {

        LiveRaceSnapshot snapshot =
                parser.parse(SAMPLE_JSON).orElseThrow();

        LiveTimingEntry entry =
                snapshot.entries().getFirst();

        assertEquals("29", entry.participantId());

        assertEquals("Team Alpha", entry.teamName());

        assertEquals(1, entry.position());

        assertEquals(13, entry.kartNumber());

        assertEquals(6, entry.totalLaps());

        assertEquals(77920L, entry.lastLapMillis());

        assertEquals(73604L, entry.bestLapMillis());

        assertNull(entry.inPit());

        assertNull(entry.lastLapTimestamp());
    }

    @Test
    void shouldParseGapAndInterval() {

        LiveRaceSnapshot snapshot =
                parser.parse(SAMPLE_JSON).orElseThrow();

        LiveTimingEntry entry =
                snapshot.entries().get(1);

        assertEquals(
                144L,
                entry.gap().milliseconds()
        );

        assertEquals(
                144L,
                entry.interval().milliseconds()
        );
    }

    @Test
    void shouldIgnoreUnsupportedMessages() {

        String json = """
                {
                    "Header": "aa58002",
                    "RaceName": "Test Session",
                    "Status": "Stop"
                }
                """;

        assertTrue(
                parser.parse(json).isEmpty()
        );
    }

    @Test
    void shouldHandleEmptyDriverList() {

        String json = """
                {
                    "Header": "aa58005",
                    "RaceName": "Empty Session",
                    "DriverList": []
                }
                """;

        LiveRaceSnapshot snapshot =
                parser.parse(json).orElseThrow();

        assertFalse(snapshot.hasParticipants());

        assertEquals(0, snapshot.participantCount());
    }

    @Test
    void shouldPreserveProviderPositions() {

        LiveRaceSnapshot snapshot =
                parser.parse(SAMPLE_JSON).orElseThrow();

        assertEquals(
                1,
                snapshot.entries().get(0).position()
        );

        assertEquals(
                2,
                snapshot.entries().get(1).position()
        );
    }

    @Test
    void shouldNotInventSessionInformation() {

        LiveRaceSnapshot snapshot =
                parser.parse(SAMPLE_JSON).orElseThrow();

        assertNull(snapshot.sessionId());

        assertEquals(
                LiveSessionType.UNKNOWN,
                snapshot.sessionType()
        );

        assertEquals(
                LiveSessionStatus.UNKNOWN,
                snapshot.sessionStatus()
        );
    }
}