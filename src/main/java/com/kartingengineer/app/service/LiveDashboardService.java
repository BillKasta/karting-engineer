package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;

import com.kartingengineer.app.provider.common.OperatingMode;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class LiveDashboardService {

    private final DashboardModeService dashboardModeService;
    private final TimingProviderManager timingProviderManager;
    private final LiveConnectionService connectionService;
    private final LiveRaceConfigurationService configurationService;
    private final LiveMyTeamService myTeamService;
    private final LiveKartStatisticsService statisticsService;
    private final LivePitTimerService pitTimerService;
    private final LiveStintMonitoringService stintService;
    private final LiveStintWarningService warningService;
    private final LivePitStopCounterService counterService;

    public LiveDashboardService(

            DashboardModeService dashboardModeService,

            TimingProviderManager timingProviderManager,

            LiveConnectionService connectionService,

            LiveRaceConfigurationService configurationService,

            LiveMyTeamService myTeamService,

            LiveKartStatisticsService statisticsService,

            LivePitTimerService pitTimerService,

            LiveStintMonitoringService stintService,

            LiveStintWarningService warningService,

            LivePitStopCounterService counterService) {

        this.dashboardModeService = dashboardModeService;
        this.timingProviderManager = timingProviderManager;
        this.connectionService = connectionService;
        this.configurationService = configurationService;
        this.myTeamService = myTeamService;
        this.statisticsService = statisticsService;
        this.pitTimerService = pitTimerService;
        this.stintService = stintService;
        this.warningService = warningService;
        this.counterService = counterService;
    }

    public Optional<LiveDashboardSnapshot> getDashboardSnapshot() {

        synchronized (timingProviderManager.getRaceLock()) {

            if (!dashboardModeService.isLiveMode()) {

                return Optional.empty();
            }

            LiveConnectionService.LiveConnectionState before =
                    connectionService.getConnectionState();

            LiveRaceConfigurationDto configuration =
                    configurationService.getConfiguration();

            LiveMyTeamDto myTeam =
                    myTeamService.getMyTeam();

            LivePitStateDto pitState =
                    statisticsService.getPitStateWithStatistics();

            LivePitTimerDto pitTimer =
                    pitTimerService.getPitTimer();

            LiveStintStatusDto stintStatus =
                    stintService.getMyTeamStint();

            List<LiveStintWarningDto> stintWarnings =
                    warningService.getMyTeamWarnings();

            LivePitStopCounterDto pitStopCounter =
                    counterService.getPitStopCounter();

            LiveConnectionService.LiveConnectionState after =
                    connectionService.getConnectionState();

            if (!sameConnectionState(before, after)) {

                return Optional.empty();
            }

            return Optional.of(

                    new LiveDashboardSnapshot(

                            OperatingMode.LIVE,

                            after.connectionGeneration(),

                            after.connectionInfo(),

                            after.snapshot(),

                            configuration,

                            myTeam,

                            pitState,

                            pitTimer,

                            stintStatus,

                            stintWarnings,

                            pitStopCounter
                    )
            );
        }
    }

    private boolean sameConnectionState(

            LiveConnectionService.LiveConnectionState before,

            LiveConnectionService.LiveConnectionState after) {

        if (before.connectionGeneration()
                != after.connectionGeneration()) {

            return false;
        }

        if (!Objects.equals(

                before.connectionInfo(),

                after.connectionInfo())) {

            return false;
        }

        LiveRaceSnapshot previous = before.snapshot();

        LiveRaceSnapshot current = after.snapshot();

        return previous == current;
    }
}