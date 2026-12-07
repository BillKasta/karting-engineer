package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;

import java.util.List;

public record TimingSnapshot(

        Race race,

        List<TimingRow> standings,

        int simulationSpeed,

        RaceConfiguration configuration,

        List<PitLaneDto> pitLanes,

        MyTeamDto myTeam,

        PitTimerDto pitTimer,

        PitStopCounterDto pitStopCounter,

        StintStatusDto stintStatus,

        List<StintWarningDto> stintWarnings

) {
}