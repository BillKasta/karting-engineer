package com.kartingengineer.app.service;

import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.provider.common.OperatingMode;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardModeServiceTest {

    private TimingProviderManager timingProviderManager;

    private DashboardModeService dashboardModeService;

    private Race race;

    @BeforeEach
    void setUp() {

        timingProviderManager =
                mock(TimingProviderManager.class);

        race = mock(Race.class);

        when(timingProviderManager.getRaceLock())
                .thenReturn(new Object());

        when(timingProviderManager.getRace())
                .thenReturn(race);

        when(race.getStatus())
                .thenReturn(RaceStatus.NOT_STARTED);

        dashboardModeService =
                new DashboardModeService(
                        timingProviderManager
                );
    }

    @Test
    void shouldStartInSimulationMode() {

        assertEquals(
                OperatingMode.SIMULATION,
                dashboardModeService.getOperatingMode()
        );

        assertTrue(
                dashboardModeService.isSimulationMode()
        );

        assertFalse(
                dashboardModeService.isLiveMode()
        );
    }

    @Test
    void shouldSwitchToLiveMode() {

        dashboardModeService.selectMode(
                OperatingMode.LIVE
        );

        assertEquals(
                OperatingMode.LIVE,
                dashboardModeService.getOperatingMode()
        );

        assertTrue(
                dashboardModeService.isLiveMode()
        );
    }

    @Test
    void shouldSwitchBackToSimulationMode() {

        dashboardModeService.selectMode(
                OperatingMode.LIVE
        );

        dashboardModeService.selectMode(
                OperatingMode.SIMULATION
        );

        assertTrue(
                dashboardModeService.isSimulationMode()
        );
    }

    @Test
    void shouldRejectSwitchDuringRunningRace() {

        when(race.getStatus())
                .thenReturn(RaceStatus.RUNNING);

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> dashboardModeService.selectMode(
                                OperatingMode.LIVE
                        )
                );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );

        assertTrue(
                dashboardModeService.isSimulationMode()
        );
    }

    @Test
    void shouldRejectSwitchDuringPausedRace() {

        when(race.getStatus())
                .thenReturn(RaceStatus.PAUSED);

        assertThrows(
                ResponseStatusException.class,
                () -> dashboardModeService.selectMode(
                        OperatingMode.LIVE
                )
        );
    }

    @Test
    void shouldAllowSwitchAfterFinishedRace() {

        when(race.getStatus())
                .thenReturn(RaceStatus.FINISHED);

        assertEquals(
                OperatingMode.LIVE,
                dashboardModeService.selectMode(
                        OperatingMode.LIVE
                )
        );
    }

    @Test
    void shouldRejectNullMode() {

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> dashboardModeService.selectMode(
                                null
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );
    }

    @Test
    void shouldAllowSelectingCurrentMode() {

        when(race.getStatus())
                .thenReturn(RaceStatus.RUNNING);

        assertEquals(
                OperatingMode.SIMULATION,
                dashboardModeService.selectMode(
                        OperatingMode.SIMULATION
                )
        );
    }
}