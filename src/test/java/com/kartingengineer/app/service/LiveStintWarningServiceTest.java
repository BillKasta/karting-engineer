package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LivePitWarningDto;
import com.kartingengineer.app.dto.LiveStintStatusDto;
import com.kartingengineer.app.dto.LiveStintWarningDto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveStintWarningServiceTest {

    private LiveStintMonitoringService stintService;

    private LiveStintWarningService service;

    @BeforeEach
    void setUp() {

        stintService =
                mock(LiveStintMonitoringService.class);

        service =
                new LiveStintWarningService(
                        stintService
                );
    }

    private void configureStint(

            Long elapsed,

            LiveStintStatusDto.Status status) {

        long minimum = 900000L;

        long maximum = 1800000L;

        when(stintService.getMyTeamStint())

                .thenReturn(

                        new LiveStintStatusDto(

                                true,

                                status != LiveStintStatusDto.Status
                                        .DATA_UNAVAILABLE,

                                true,

                                1L,
                                "race-1",

                                "29",
                                "Team Alpha",
                                21,

                                1,
                                "stint-1",

                                elapsed,
                                minimum,
                                maximum,

                                elapsed == null

                                        ? null

                                        : Math.max(
                                        0L,
                                        minimum - elapsed
                                ),

                                elapsed == null

                                        ? null

                                        : Math.max(
                                        0L,
                                        maximum - elapsed
                                ),

                                elapsed == null

                                        ? null

                                        : elapsed >= minimum,

                                elapsed == null

                                        ? null

                                        : elapsed >= maximum,

                                status
                        )
                );
    }

    @Test
    void shouldNotWarnBeforeThreshold() {

        configureStint(

                1200000L,

                LiveStintStatusDto.Status.WITHIN_LIMITS
        );

        assertTrue(

                service.getMyTeamWarnings()
                        .isEmpty()
        );
    }

    @Test
    void shouldReturnTwoMinuteWarning() {

        configureStint(

                1680000L,

                LiveStintStatusDto.Status
                        .TWO_MINUTES_REMAINING
        );

        List<LiveStintWarningDto> warnings =
                service.getMyTeamWarnings();

        assertEquals(

                1,

                warnings.size()
        );

        assertEquals(

                LiveStintWarningDto.WarningType
                        .TWO_MINUTES_REMAINING,

                warnings.get(0).warningType()
        );

        assertEquals(

                120000L,

                warnings.get(0).remainingMillis()
        );
    }

    @Test
    void shouldReturnOneMinuteWarning() {

        configureStint(

                1740000L,

                LiveStintStatusDto.Status
                        .ONE_MINUTE_REMAINING
        );

        List<LiveStintWarningDto> warnings =
                service.getMyTeamWarnings();

        assertEquals(

                2,

                warnings.size()
        );

        assertEquals(

                LiveStintWarningDto.WarningType
                        .ONE_MINUTE_REMAINING,

                warnings.get(1).warningType()
        );
    }

    @Test
    void shouldReturnMaximumReachedWarning() {

        configureStint(

                1800000L,

                LiveStintStatusDto.Status.MAXIMUM_REACHED
        );

        List<LiveStintWarningDto> warnings =
                service.getMyTeamWarnings();

        assertEquals(

                3,

                warnings.size()
        );

        assertEquals(

                LiveStintWarningDto.WarningType
                        .MAXIMUM_REACHED,

                warnings.get(2).warningType()
        );
    }

    @Test
    void shouldPreserveWarningIds() {

        configureStint(

                1750000L,

                LiveStintStatusDto.Status
                        .ONE_MINUTE_REMAINING
        );

        List<LiveStintWarningDto> first =
                service.getMyTeamWarnings();

        List<LiveStintWarningDto> second =
                service.getMyTeamWarnings();

        assertEquals(

                first.get(0).warningId(),

                second.get(0).warningId()
        );

        assertEquals(

                first.get(1).warningId(),

                second.get(1).warningId()
        );
    }

    @Test
    void shouldNotWarnDuringPitStop() {

        configureStint(

                1850000L,

                LiveStintStatusDto.Status.IN_PIT
        );

        assertTrue(

                service.getMyTeamWarnings()
                        .isEmpty()
        );
    }

    @Test
    void shouldNotWarnDuringDataLoss() {

        configureStint(

                null,

                LiveStintStatusDto.Status
                        .DATA_UNAVAILABLE
        );

        assertTrue(

                service.getMyTeamWarnings()
                        .isEmpty()
        );
    }

    @Test
    void shouldWarnBeforeMinimumStint() {

        configureStint(

                600000L,

                LiveStintStatusDto.Status.BELOW_MINIMUM
        );

        LivePitWarningDto warning =
                service.getPitWarning("29");

        assertTrue(warning.warningRequired());

        assertEquals(

                300000L,

                warning.remainingMillis()
        );
    }

    @Test
    void shouldNotWarnAfterMinimumStint() {

        configureStint(

                1200000L,

                LiveStintStatusDto.Status.WITHIN_LIMITS
        );

        assertFalse(

                service.getPitWarning("29")
                        .warningRequired()
        );
    }

    @Test
    void shouldNotWarnOtherTeams() {

        configureStint(

                600000L,

                LiveStintStatusDto.Status.BELOW_MINIMUM
        );

        assertFalse(

                service.getPitWarning("30")
                        .warningRequired()
        );
    }

    @Test
    void shouldWarnWhenMinimumCannotBeVerified() {

        configureStint(

                null,

                LiveStintStatusDto.Status.UNKNOWN_START
        );

        LivePitWarningDto warning =
                service.getPitWarning("29");

        assertTrue(warning.warningRequired());

        assertNull(warning.remainingMillis());

        assertTrue(warning.estimated());
    }
}