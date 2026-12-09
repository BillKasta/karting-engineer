package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.dto.PitStopCounterDto;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.provider.TimingDataProvider;

import org.springframework.stereotype.Service;

@Service
public class PitStopCounterService {

    private final TimingProviderManager timingProviderManager;

    private final RaceConfigurationService raceConfigurationService;

    private final MyTeamService myTeamService;

    public PitStopCounterService(
            TimingProviderManager timingProviderManager,
            RaceConfigurationService raceConfigurationService,
            MyTeamService myTeamService) {

        this.timingProviderManager = timingProviderManager;

        this.raceConfigurationService =
                raceConfigurationService;

        this.myTeamService = myTeamService;
    }

    public PitStopCounterDto getPitStopCounter() {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            RaceConfiguration configuration =
                    raceConfigurationService.getConfiguration();

            MyTeamDto myTeam =
                    myTeamService.getMyTeam();

            if (configuration == null
                    || configuration.minimumPitStops() == null
                    || !myTeam.selected()) {

                return hiddenCounter();
            }

            int teamId = myTeam.teamId();

            int requiredPitStops =
                    configuration.minimumPitStops();

            long minimumPitMillis =
                    configuration.minPitSeconds() * 1000L;

            int completedPitStops = (int) timingProviderManager
                    .getPitStopHistory()
                    .stream()
                    .filter(pitStop ->
                            pitStop.teamId() == teamId
                    )
                    .filter(PitStop::isCompleted)
                    .filter(pitStop ->
                            pitStop.pitLapTimeMillis() != null
                    )
                    .filter(pitStop ->
                            pitStop.pitLapTimeMillis()
                                    >= minimumPitMillis
                    )
                    .count();

            int remainingPitStops = Math.max(
                    0,
                    requiredPitStops - completedPitStops
            );

            boolean requirementCompleted =
                    remainingPitStops == 0;

            return new PitStopCounterDto(
                    true,
                    teamId,
                    requiredPitStops,
                    completedPitStops,
                    remainingPitStops,
                    requirementCompleted
            );
        }
    }

    private PitStopCounterDto hiddenCounter() {

        return new PitStopCounterDto(
                false,
                null,
                null,
                0,
                0,
                false
        );
    }
}