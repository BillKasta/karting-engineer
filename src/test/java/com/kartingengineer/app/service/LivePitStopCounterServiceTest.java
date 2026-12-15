package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;

import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;

import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LivePitStopCounterServiceTest {

    private LiveMyTeamService myTeamService;

    private LivePitService pitService;

    private LiveRaceConfigurationService configurationService;

    private LivePitStopCounterService service;

    @BeforeEach
    void setUp() {

        myTeamService =
                mock(LiveMyTeamService.class);

        pitService =
                mock(LivePitService.class);

        configurationService =
                mock(LiveRaceConfigurationService.class);

        service = new LivePitStopCounterService(

                myTeamService,

                pitService,

                configurationService
        );

        configureMyTeam(true, true);

        configureRace(5);

        configurePitState(true);

        configureHistory();
    }

    private void configureMyTeam(

            boolean selected,

            boolean available) {

        when(myTeamService.getMyTeam())

                .thenReturn(

                        new LiveMyTeamDto(

                                selected,

                                available,

                                1L,

                                TimingProviderType.PIXELCOM,

                                "race-1",

                                selected ? "29" : null,

                                selected ? "Team Alpha" : null,

                                null,

                                selected ? 21 : null,

                                selected ? 1 : null,

                                selected ? 20 : null
                        )
                );
    }

    private void configureRace(
            Integer requiredPitStops) {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(

                        1,

                        15,

                        30,

                        120,

                        requiredPitStops,

                        List.of(
                                List.of(13, 22, 23)
                        )
                );

        when(configurationService.getConfiguration())

                .thenReturn(

                        new LiveRaceConfigurationDto(

                                true,

                                1L,

                                TimingProviderType.PIXELCOM,

                                "race-1",

                                "Endurance Race",

                                configuration
                        )
                );
    }

    private void configurePitState(
            boolean dataAvailable) {

        when(pitService.getPitState())

                .thenReturn(

                        new LivePitStateDto(

                                true,

                                dataAvailable,

                                1L,

                                "race-1",

                                List.of(),

                                List.of(),

                                0
                        )
                );
    }

    private void configureHistory(
            LivePitStop... stops) {

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(stops)
                );
    }

    private LivePitStop createStop(

            long id,

            long generation,

            String sessionId,

            String participantId,

            Long pitLapTime,

            boolean completed) {

        Instant entry =
                Instant.now().minusSeconds(180);

        return new LivePitStop(

                id,

                generation,

                sessionId,

                participantId,

                "Team " + participantId,

                1,

                13,

                21,

                20,

                entry,

                null,

                completed

                        ? entry.plusSeconds(120)

                        : null,

                pitLapTime
        );
    }

    private LivePitStop validStop(long id) {

        return createStop(

                id,

                1L,

                "race-1",

                "29",

                125000L,

                true
        );
    }

    @Test
    void shouldStartWithZeroCompletedPitStops() {

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertTrue(result.visible());

        assertEquals(0, result.validPitStops());

        assertEquals(5, result.remainingPitStops());

        assertFalse(result.requirementCompleted());
    }

    @Test
    void shouldCountValidPitStops() {

        configureHistory(

                validStop(1L),

                validStop(2L)
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertEquals(2, result.completedPitStops());

        assertEquals(2, result.validPitStops());

        assertEquals(3, result.remainingPitStops());
    }

    @Test
    void shouldCountPitStopExactlyAtMinimum() {

        configureHistory(

                createStop(

                        1L,

                        1L,

                        "race-1",

                        "29",

                        120000L,

                        true
                )
        );

        assertEquals(

                1,

                service.getPitStopCounter()
                        .validPitStops()
        );
    }

    @Test
    void shouldNotCountPitStopBelowMinimumAsValid() {

        configureHistory(

                createStop(

                        1L,

                        1L,

                        "race-1",

                        "29",

                        119999L,

                        true
                )
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertEquals(1, result.completedPitStops());

        assertEquals(0, result.validPitStops());

        assertEquals(1, result.invalidPitStops());

        assertEquals(5, result.remainingPitStops());
    }

    @Test
    void shouldNotCountActivePitStopAsCompleted() {

        configureHistory(

                createStop(

                        1L,

                        1L,

                        "race-1",

                        "29",

                        null,

                        false
                )
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertEquals(1, result.activePitStops());

        assertEquals(0, result.completedPitStops());

        assertEquals(0, result.validPitStops());
    }

    @Test
    void shouldExcludeOtherTeams() {

        configureHistory(

                validStop(1L),

                createStop(

                        2L,

                        1L,

                        "race-1",

                        "30",

                        125000L,

                        true
                )
        );

        assertEquals(

                1,

                service.getPitStopCounter()
                        .validPitStops()
        );
    }

    @Test
    void shouldExcludeOtherConnections() {

        configureHistory(

                validStop(1L),

                createStop(

                        2L,

                        0L,

                        "race-1",

                        "29",

                        125000L,

                        true
                )
        );

        assertEquals(

                1,

                service.getPitStopCounter()
                        .validPitStops()
        );
    }

    @Test
    void shouldExcludeOtherSessions() {

        configureHistory(

                validStop(1L),

                createStop(

                        2L,

                        1L,

                        "old-race",

                        "29",

                        125000L,

                        true
                )
        );

        assertEquals(

                1,

                service.getPitStopCounter()
                        .validPitStops()
        );
    }

    @Test
    void shouldDetectCompletedRequirement() {

        configureHistory(

                validStop(1L),

                validStop(2L),

                validStop(3L),

                validStop(4L),

                validStop(5L)
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertEquals(5, result.validPitStops());

        assertEquals(0, result.remainingPitStops());

        assertTrue(result.requirementCompleted());
    }

    @Test
    void shouldNotReturnNegativeRemainingPitStops() {

        configureRace(1);

        configureHistory(

                validStop(1L),

                validStop(2L),

                validStop(3L)
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertEquals(3, result.validPitStops());

        assertEquals(0, result.remainingPitStops());

        assertTrue(result.requirementCompleted());
    }

    @Test
    void shouldHideCounterWithoutSelectedTeam() {

        configureMyTeam(false, false);

        assertFalse(

                service.getPitStopCounter()
                        .visible()
        );
    }

    @Test
    void shouldHideCounterWithoutMinimumPitStops() {

        configureRace(null);

        assertFalse(

                service.getPitStopCounter()
                        .visible()
        );
    }

    @Test
    void shouldAcceptZeroRequiredPitStops() {

        configureRace(0);

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertTrue(result.visible());

        assertTrue(result.requirementCompleted());

        assertEquals(0, result.remainingPitStops());
    }

    @Test
    void shouldPreserveKnownCountDuringDataLoss() {

        configureMyTeam(true, false);

        configurePitState(false);

        configureHistory(

                validStop(1L),

                validStop(2L)
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertTrue(result.visible());

        assertFalse(result.dataAvailable());

        assertEquals(2, result.validPitStops());

        assertEquals(3, result.remainingPitStops());
    }

    @Test
    void shouldNotCountUnverifiedPitLapAsValid() {

        configureHistory(

                createStop(

                        1L,

                        1L,

                        "race-1",

                        "29",

                        null,

                        true
                )
        );

        LivePitStopCounterDto result =
                service.getPitStopCounter();

        assertEquals(1, result.completedPitStops());

        assertEquals(1, result.unverifiedPitStops());

        assertEquals(0, result.validPitStops());

        assertEquals(5, result.remainingPitStops());
    }
}