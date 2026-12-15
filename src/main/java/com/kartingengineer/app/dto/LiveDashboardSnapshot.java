package com.kartingengineer.app.dto;

import com.kartingengineer.app.provider.common.OperatingMode;
import com.kartingengineer.app.provider.common.ProviderConnectionInfo;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;

import java.util.List;

public record LiveDashboardSnapshot(

        OperatingMode operatingMode,

        long connectionGeneration,

        ProviderConnectionInfo connectionInfo,

        LiveRaceSnapshot raceSnapshot,

        LiveRaceConfigurationDto configuration,

        LiveMyTeamDto myTeam,

        LivePitStateDto pitState,

        LivePitTimerDto pitTimer,

        LiveStintStatusDto stintStatus,

        List<LiveStintWarningDto> stintWarnings,

        LivePitStopCounterDto pitStopCounter

) {

    public LiveDashboardSnapshot {

        stintWarnings = stintWarnings == null

                ? List.of()

                : List.copyOf(stintWarnings);
    }

    public LiveDashboardSnapshot(

            OperatingMode operatingMode,

            long connectionGeneration,

            ProviderConnectionInfo connectionInfo,

            LiveRaceSnapshot raceSnapshot) {

        this(

                operatingMode,

                connectionGeneration,

                connectionInfo,

                raceSnapshot,

                null,

                null,

                null,

                null,

                null,

                List.of(),

                null
        );
    }
}