package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveDashboardServiceTest {

    private DashboardModeService dashboardModeService;
    private TimingProviderManager manager;
    private LiveConnectionService connectionService;
    private LiveRaceConfigurationService configurationService;
    private LiveMyTeamService myTeamService;
    private LiveKartStatisticsService statisticsService;
    private LivePitTimerService pitTimerService;
    private LiveStintMonitoringService stintService;
    private LiveStintWarningService warningService;
    private LivePitStopCounterService counterService;

    private LiveDashboardService service;

    private LiveConnectionService.LiveConnectionState state;

    @BeforeEach
    void setUp() {

        dashboardModeService =
                mock(DashboardModeService.class);

        manager =
                mock(TimingProviderManager.class);

        connectionService =
                mock(LiveConnectionService.class);

        configurationService =
                mock(LiveRaceConfigurationService.class);

        myTeamService =
                mock(LiveMyTeamService.class);

        statisticsService =
                mock(LiveKartStatisticsService.class);

        pitTimerService =
                mock(LivePitTimerService.class);

        stintService =
                mock(LiveStintMonitoringService.class);

        warningService =
                mock(LiveStintWarningService.class);

        counterService =
                mock(LivePitStopCounterService.class);

        service = new LiveDashboardService(

                dashboardModeService,
                manager,
                connectionService,
                configurationService,
                myTeamService,
                statisticsService,
                pitTimerService,
                stintService,
                warningService,
                counterService
        );

        when(manager.getRaceLock())
                .thenReturn(new Object());

        when(dashboardModeService.isLiveMode())
                .thenReturn(true);

        state = createState(1L);

        when(connectionService.getConnectionState())
                .thenReturn(state);

        when(warningService.getMyTeamWarnings())
                .thenReturn(List.of());
    }

    private LiveConnectionService.LiveConnectionState
    createState(long generation) {

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(

                        OperatingMode.LIVE,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.CONNECTED,

                        Instant.now(),

                        null,

                        "Test connection"
                );

        return new LiveConnectionService.LiveConnectionState(

                generation,

                info,

                null
        );
    }

    @Test
    void shouldCreateLiveDashboardSnapshot() {

        LiveDashboardSnapshot snapshot =
                service.getDashboardSnapshot()
                        .orElseThrow();

        assertEquals(

                OperatingMode.LIVE,

                snapshot.operatingMode()
        );

        assertEquals(

                1L,

                snapshot.connectionGeneration()
        );

        assertEquals(

                TimingProviderType.PIXELCOM,

                snapshot.connectionInfo()
                        .providerType()
        );
    }

    @Test
    void shouldNotCreateSnapshotInSimulationMode() {

        when(dashboardModeService.isLiveMode())
                .thenReturn(false);

        assertTrue(

                service.getDashboardSnapshot()
                        .isEmpty()
        );

        verifyNoInteractions(connectionService);
    }

    @Test
    void shouldCollectAllDashboardComponents() {

        service.getDashboardSnapshot()
                .orElseThrow();

        verify(configurationService)
                .getConfiguration();

        verify(myTeamService)
                .getMyTeam();

        verify(statisticsService)
                .getPitStateWithStatistics();

        verify(pitTimerService)
                .getPitTimer();

        verify(stintService)
                .getMyTeamStint();

        verify(warningService)
                .getMyTeamWarnings();

        verify(counterService)
                .getPitStopCounter();
    }

    @Test
    void shouldRejectSnapshotWhenConnectionChanges() {

        when(connectionService.getConnectionState())

                .thenReturn(

                        state,

                        createState(2L)
                );

        assertTrue(

                service.getDashboardSnapshot()
                        .isEmpty()
        );
    }

    @Test
    void shouldAllowConnectionWithoutRaceData() {

        LiveDashboardSnapshot snapshot =
                service.getDashboardSnapshot()
                        .orElseThrow();

        assertNull(snapshot.raceSnapshot());

        assertEquals(

                ConnectionStatus.CONNECTED,

                snapshot.connectionInfo()
                        .status()
        );
    }

    @Test
    void shouldIncludeSelectedTeam() {

        LiveMyTeamDto myTeam =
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
                        2,
                        46
                );

        when(myTeamService.getMyTeam())
                .thenReturn(myTeam);

        LiveDashboardSnapshot snapshot =
                service.getDashboardSnapshot()
                        .orElseThrow();

        assertEquals(

                myTeam,

                snapshot.myTeam()
        );
    }
}