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

class LivePitTimerServiceTest {

    private LiveMyTeamService myTeamService;

    private LivePitService pitService;

    private LiveRaceConfigurationService configurationService;

    private LivePitTimerService service;

    @BeforeEach
    void setUp() {

        myTeamService =
                mock(LiveMyTeamService.class);

        pitService =
                mock(LivePitService.class);

        configurationService =
                mock(LiveRaceConfigurationService.class);

        service = new LivePitTimerService(

                myTeamService,

                pitService,

                configurationService
        );

        when(myTeamService.getMyTeam())

                .thenReturn(

                        new LiveMyTeamDto(

                                true,

                                true,

                                1L,

                                TimingProviderType.PIXELCOM,

                                "race-1",

                                "29",

                                "Team Alpha",

                                null,

                                21,

                                1,

                                20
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

                                new LiveRaceConfiguration(

                                        1,

                                        15,

                                        30,

                                        120,

                                        5,

                                        List.of(
                                                List.of(21, 22)
                                        )
                                )
                        )
                );

        configurePitState(true);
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

    private LivePitStop createStop(
            Instant lapStart,
            Instant completion,
            Long lapTime) {

        return new LivePitStop(

                1L,

                1L,

                "race-1",

                "29",

                "Team Alpha",

                1,

                13,

                21,

                20,

                Instant.now().minusSeconds(10),

                lapStart,

                completion,

                lapTime
        );
    }

    @Test
    void shouldHideTimerWithoutPitStop() {

        assertFalse(
                service.getPitTimer().visible()
        );
    }

    @Test
    void shouldDisplayActiveTimerBelowMinimum() {

        when(pitService.getActivePitStop("29"))

                .thenReturn(

                        createStop(
                                Instant.now().minusSeconds(60),
                                null,
                                null
                        )
                );

        LivePitTimerDto timer =
                service.getPitTimer();

        assertTrue(timer.visible());

        assertFalse(timer.estimated());

        assertEquals(
                LivePitTimerDto.Status.BELOW_MINIMUM,
                timer.status()
        );
    }

    @Test
    void shouldDetectMinimumTimeReached() {

        when(pitService.getActivePitStop("29"))

                .thenReturn(

                        createStop(
                                Instant.now().minusSeconds(130),
                                null,
                                null
                        )
                );

        LivePitTimerDto timer =
                service.getPitTimer();

        assertEquals(
                LivePitTimerDto.Status.MINIMUM_REACHED,
                timer.status()
        );

        assertEquals(
                0L,
                timer.remainingMillis()
        );
    }

    @Test
    void shouldMarkUnknownLapStartAsEstimated() {

        when(pitService.getActivePitStop("29"))

                .thenReturn(
                        createStop(null, null, null)
                );

        LivePitTimerDto timer =
                service.getPitTimer();

        assertTrue(timer.estimated());

        assertNull(timer.remainingMillis());

        assertEquals(
                LivePitTimerDto.Status.ESTIMATED,
                timer.status()
        );
    }

    @Test
    void shouldDisplayCompletedValidPitStop() {

        when(pitService.getLastCompletedPitStop("29"))

                .thenReturn(

                        createStop(

                                null,

                                Instant.now(),

                                125000L
                        )
                );

        LivePitTimerDto timer =
                service.getPitTimer();

        assertTrue(timer.completed());

        assertFalse(timer.estimated());

        assertEquals(
                125000L,
                timer.elapsedMillis()
        );

        assertEquals(
                LivePitTimerDto.Status.COMPLETED_VALID,
                timer.status()
        );
    }

    @Test
    void shouldDisplayCompletedInvalidPitStop() {

        when(pitService.getLastCompletedPitStop("29"))

                .thenReturn(

                        createStop(

                                null,

                                Instant.now(),

                                110000L
                        )
                );

        LivePitTimerDto timer =
                service.getPitTimer();

        assertEquals(
                LivePitTimerDto.Status.COMPLETED_INVALID,
                timer.status()
        );

        assertEquals(
                10000L,
                timer.remainingMillis()
        );
    }

    @Test
    void shouldHideOldCompletedPitStop() {

        when(pitService.getLastCompletedPitStop("29"))

                .thenReturn(

                        createStop(

                                null,

                                Instant.now().minusSeconds(61),

                                125000L
                        )
                );

        assertFalse(
                service.getPitTimer().visible()
        );
    }

    @Test
    void shouldMarkTimerUnavailableDuringDataLoss() {

        when(pitService.getActivePitStop("29"))

                .thenReturn(
                        createStop(null, null, null)
                );

        configurePitState(false);

        LivePitTimerDto timer =
                service.getPitTimer();

        assertTrue(timer.visible());

        assertFalse(timer.dataAvailable());

        assertNull(timer.elapsedMillis());

        assertEquals(
                LivePitTimerDto.Status.DATA_UNAVAILABLE,
                timer.status()
        );
    }


    @Test
    void shouldPreserveIndependentTimerMeasurement() {

        Instant detectedAt = Instant.now();

        LivePitStop active = createStop(
                detectedAt.minusSeconds(119),
                null,
                null
        );

        LivePitStop completed = active.complete(
                detectedAt.minusSeconds(1),
                125000L,
                detectedAt
        );

        when(pitService.getLastCompletedPitStop("29"))
                .thenReturn(completed);

        LivePitTimerDto timer = service.getPitTimer();

        assertTrue(timer.completed());

        assertEquals(
                125000L,
                timer.elapsedMillis()
        );

        assertEquals(
                119000L,
                timer.internalElapsedMillis()
        );

        assertFalse(timer.internalEstimated());

        assertEquals(
                119000L,
                service.getPitTimer().internalElapsedMillis()
        );
    }

    @Test
    void shouldPreserveEstimatedInternalTimer() {

        LivePitStop active =
                createStop(null, null, null);

        Instant detectedAt =
                active.entryTimestamp().plusSeconds(9);

        LivePitStop completed = active.complete(
                active.entryTimestamp().plusSeconds(8),
                125000L,
                detectedAt
        );

        when(pitService.getLastCompletedPitStop("29"))
                .thenReturn(completed);

        LivePitTimerDto timer = service.getPitTimer();

        assertEquals(
                9000L,
                timer.internalElapsedMillis()
        );

        assertTrue(timer.internalEstimated());

        assertEquals(
                125000L,
                timer.elapsedMillis()
        );
    }

    @Test
    void shouldValidateUsingOfficialTimeOnly() {

        Instant detectedAt = Instant.now();

        LivePitStop completed = createStop(
                detectedAt.minusSeconds(125),
                null,
                null
        ).complete(
                detectedAt.minusSeconds(1),
                110000L,
                detectedAt
        );

        when(pitService.getLastCompletedPitStop("29"))
                .thenReturn(completed);

        LivePitTimerDto timer = service.getPitTimer();

        assertEquals(
                125000L,
                timer.internalElapsedMillis()
        );

        assertEquals(
                110000L,
                timer.elapsedMillis()
        );

        assertEquals(
                LivePitTimerDto.Status.COMPLETED_INVALID,
                timer.status()
        );
    }

    @Test
    void shouldDisplayDelayedCompletionFromDetectionTime() {

        Instant detectedAt = Instant.now();

        LivePitStop completed = createStop(
                detectedAt.minusSeconds(125),
                null,
                null
        ).complete(
                detectedAt.minusSeconds(6),
                123000L,
                detectedAt
        );

        when(pitService.getLastCompletedPitStop("29"))
                .thenReturn(completed);

        LivePitTimerDto timer = service.getPitTimer();

        assertTrue(timer.visible());

        assertTrue(timer.completed());

        assertEquals(
                125000L,
                timer.internalElapsedMillis()
        );
    }

    @Test
    void shouldNotInventInternalTimeForRecoveredPit() {

        LivePitStop completed = createStop(
                null,
                null,
                null
        ).recover(Instant.now());

        when(pitService.getLastCompletedPitStop("29"))
                .thenReturn(completed);

        LivePitTimerDto timer = service.getPitTimer();

        assertTrue(timer.completed());

        assertNull(timer.elapsedMillis());

        assertNull(timer.internalElapsedMillis());

        assertEquals(
                LivePitTimerDto.Status.DATA_UNAVAILABLE,
                timer.status()
        );
    }

}
