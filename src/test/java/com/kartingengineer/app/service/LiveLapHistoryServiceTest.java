package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LiveLap;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiveLapHistoryServiceTest {

    private LiveLapHistoryService service;

    private Instant timestamp;

    @BeforeEach
    void setUp() {

        service = new LiveLapHistoryService();

        timestamp = Instant.parse(
                "2026-12-09T12:00:00Z"
        );
    }

    private LiveTimingEntry createEntry(

            String participantId,

            Integer kartNumber,

            Integer lapNumber,

            Long lapTimeMillis) {

        return new LiveTimingEntry(

                participantId,

                "Team " + participantId,

                null,

                1,

                kartNumber,

                lapNumber,

                lapTimeMillis,

                52000L,

                LiveTimingGap.unknown(),

                LiveTimingGap.unknown(),

                null,

                null
        );
    }

    private LiveRaceSnapshot createSnapshot(

            String sessionId,

            LiveTimingEntry... entries) {

        timestamp = timestamp.plusSeconds(1);

        return new LiveRaceSnapshot(

                TimingProviderType.PIXELCOM,

                sessionId,

                "Endurance Race",

                LiveSessionType.ENDURANCE,

                LiveSessionStatus.RUNNING,

                7200000L,

                1200000L,

                6000000L,

                null,

                timestamp,

                List.of(entries)
        );
    }

    @Test
    void shouldRecordFirstKnownLap() {

        service.acceptSnapshot(

                1L,

                createSnapshot(
                        "race-1",
                        createEntry(
                                "29",
                                13,
                                20,
                                53000L
                        )
                )
        );

        assertEquals(
                1,
                service.getRecordedLapCount()
        );

        LiveLap lap =
                service.getAllLaps().get(0);

        assertEquals(
                20,
                lap.lapNumber()
        );

        assertEquals(
                53000L,
                lap.lapTimeMillis()
        );
    }

    @Test
    void shouldPreventDuplicateLaps() {

        LiveRaceSnapshot snapshot =
                createSnapshot(
                        "race-1",
                        createEntry(
                                "29",
                                13,
                                10,
                                53000L
                        )
                );

        service.acceptSnapshot(1L, snapshot);

        service.acceptSnapshot(1L, snapshot);

        service.acceptSnapshot(1L, snapshot);

        assertEquals(
                1,
                service.getRecordedLapCount()
        );
    }

    @Test
    void shouldRecordNextLap() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 11, 53100L)
                )
        );

        assertEquals(
                2,
                service.getRecordedLapCount()
        );
    }

    @Test
    void shouldNotInventMissingLaps() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 14, 53200L)
                )
        );

        List<LiveLap> laps =
                service.getAllLaps();

        assertEquals(
                2,
                laps.size()
        );

        assertEquals(
                10,
                laps.get(0).lapNumber()
        );

        assertEquals(
                14,
                laps.get(1).lapNumber()
        );
    }

    @Test
    void shouldPreserveHistoryAfterKartChange() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 21, 11, 54000L)
                )
        );

        List<LiveLap> laps =
                service.getParticipantLaps("29");

        assertEquals(
                2,
                laps.size()
        );

        assertEquals(
                13,
                laps.get(0).kartNumber()
        );

        assertEquals(
                21,
                laps.get(1).kartNumber()
        );
    }

    @Test
    void shouldSeparateParticipants() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",

                        createEntry("29", 13, 10, 53000L),

                        createEntry("30", 17, 10, 53400L)
                )
        );

        assertEquals(
                2,
                service.getRecordedLapCount()
        );

        assertEquals(
                1,
                service.getParticipantLaps("29").size()
        );

        assertEquals(
                1,
                service.getParticipantLaps("30").size()
        );
    }

    @Test
    void shouldIgnoreUnknownLapTime() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, null)
                )
        );

        assertEquals(
                0,
                service.getRecordedLapCount()
        );
    }

    @Test
    void shouldAcceptDelayedLapTime() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, null)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        assertEquals(
                1,
                service.getRecordedLapCount()
        );
    }

    @Test
    void shouldIgnoreDecreasingLapNumber() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 12, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 11, 53400L)
                )
        );

        assertEquals(
                1,
                service.getRecordedLapCount()
        );
    }

    @Test
    void shouldResetAfterConnectionChange() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        service.acceptSnapshot(
                2L,
                createSnapshot(
                        "race-2",
                        createEntry("30", 17, 1, 54000L)
                )
        );

        assertEquals(
                1,
                service.getRecordedLapCount()
        );

        assertTrue(
                service.getParticipantLaps("29").isEmpty()
        );

        assertEquals(
                2L,
                service.getConnectionGeneration()
        );
    }

    @Test
    void shouldResetAfterSessionChange() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 20, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-2",
                        createEntry("29", 13, 1, 54000L)
                )
        );

        assertEquals(
                1,
                service.getRecordedLapCount()
        );

        assertEquals(
                1,
                service.getAllLaps().get(0).lapNumber()
        );
    }

    @Test
    void shouldIgnoreOlderConnection() {

        service.acceptSnapshot(
                2L,
                createSnapshot(
                        "race-2",
                        createEntry("29", 13, 1, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("30", 17, 20, 54000L)
                )
        );

        assertEquals(
                1,
                service.getRecordedLapCount()
        );

        assertTrue(
                service.getParticipantLaps("30").isEmpty()
        );
    }

    @Test
    void shouldIgnoreOlderSnapshot() {

        LiveRaceSnapshot older =
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 12, 53000L)
                );

        LiveRaceSnapshot newer =
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 54000L)
                );

        service.acceptSnapshot(1L, newer);

        service.acceptSnapshot(1L, older);

        assertEquals(
                1,
                service.getRecordedLapCount()
        );

        assertEquals(
                10,
                service.getAllLaps().get(0).lapNumber()
        );
    }

    @Test
    void shouldFindLapsByKartNumber() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 21, 11, 54000L)
                )
        );

        assertEquals(
                1,
                service.getKartLaps(13).size()
        );

        assertEquals(
                1,
                service.getKartLaps(21).size()
        );

        assertTrue(
                service.getKartLaps(99).isEmpty()
        );
    }

    @Test
    void shouldClearHistory() {

        service.acceptSnapshot(
                1L,
                createSnapshot(
                        "race-1",
                        createEntry("29", 13, 10, 53000L)
                )
        );

        service.clear(2L);

        assertEquals(
                0,
                service.getRecordedLapCount()
        );

        assertEquals(
                2L,
                service.getConnectionGeneration()
        );
    }
}