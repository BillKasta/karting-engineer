package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.dto.StintStatusDto;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.StintStatus;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.model.TeamStatus;
import com.kartingengineer.app.provider.TimingDataProvider;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;

@Service
public class StintMonitoringService {

    private static final long ONE_MINUTE_MILLIS = 60_000L;

    private static final long TWO_MINUTES_MILLIS = 120_000L;

    private final TimingProviderManager timingProviderManager;

    private final RaceConfigurationService raceConfigurationService;

    private final MyTeamService myTeamService;

    public StintMonitoringService(
            TimingProviderManager timingProviderManager,
            RaceConfigurationService raceConfigurationService,
            MyTeamService myTeamService) {

        this.timingProviderManager = timingProviderManager;

        this.raceConfigurationService =
                raceConfigurationService;

        this.myTeamService = myTeamService;
    }

    public StintStatusDto getMyTeamStint() {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            MyTeamDto myTeam =
                    myTeamService.getMyTeam();

            if (!myTeam.selected()) {

                return hiddenStatus();
            }

            return getTeamStint(myTeam.teamId());
        }
    }

    public StintStatusDto getTeamStint(int teamId) {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            timingProviderManager.update();

            Race race = provider.getRace();

            Team team = race.getTeams()
                    .stream()
                    .filter(existingTeam ->
                            existingTeam.getId() == teamId
                    )
                    .findFirst()
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.NOT_FOUND,
                                    "Team not found"
                            )
                    );

            RaceConfiguration configuration =
                    raceConfigurationService.getConfiguration();

            if (configuration == null) {

                return hiddenStatus();
            }

            if (configuration.minStintMinutes() == null
                    && configuration.maxStintMinutes() == null) {

                return hiddenStatus();
            }

            return calculateStint(
                    team,
                    race,
                    configuration,
                    timingProviderManager.getPitStopHistory(),
                    timingProviderManager.getActivePitStop(teamId)
            );
        }
    }

    public List<StintStatusDto> getAllTeamStints() {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            timingProviderManager.update();

            Race race = provider.getRace();

            RaceConfiguration configuration =
                    raceConfigurationService.getConfiguration();

            if (configuration == null) {

                return List.of();
            }

            if (configuration.minStintMinutes() == null
                    && configuration.maxStintMinutes() == null) {

                return List.of();
            }

            List<PitStop> pitStopHistory =
                    timingProviderManager.getPitStopHistory();

            return race.getTeams()
                    .stream()
                    .map(team -> calculateStint(
                            team,
                            race,
                            configuration,
                            pitStopHistory,
                            timingProviderManager.getActivePitStop(
                                    team.getId()
                            )
                    ))
                    .toList();
        }
    }

    private StintStatusDto calculateStint(
            Team team,
            Race race,
            RaceConfiguration configuration,
            List<PitStop> pitStopHistory,
            PitStop activePitStop) {

        List<PitStop> completedPitStops =
                pitStopHistory.stream()
                        .filter(pitStop ->
                                pitStop.teamId() == team.getId()
                        )
                        .filter(PitStop::isCompleted)
                        .toList();

        int stintNumber =
                completedPitStops.size() + 1;

        PitStop previousPitStop =
                completedPitStops.stream()
                        .max(Comparator.comparingLong(
                                pitStop ->
                                        pitStop.completionRaceTimeMillis()
                        ))
                        .orElse(null);

        long stintStartTime = previousPitStop == null

                ? 0L

                : previousPitStop.completionRaceTimeMillis();

        boolean inPit =
                team.getStatus() == TeamStatus.IN_PIT
                        && activePitStop != null;

        long currentRaceTime =
                race.getElapsedTimeMillis();

        long stintEndTime = inPit

                ? activePitStop.entryRaceTimeMillis()

                : currentRaceTime;

        long elapsedMillis = Math.max(
                0L,
                stintEndTime - stintStartTime
        );

        Long minimumMillis =
                configuration.minStintMinutes() == null

                        ? null

                        : configuration.minStintMinutes()
                        * 60_000L;

        Long maximumMillis =
                configuration.maxStintMinutes() == null

                        ? null

                        : configuration.maxStintMinutes()
                        * 60_000L;

        Long remainingToMinimumMillis =
                minimumMillis == null

                        ? null

                        : Math.max(
                        0L,
                        minimumMillis - elapsedMillis
                );

        Long remainingToMaximumMillis =
                maximumMillis == null

                        ? null

                        : Math.max(
                        0L,
                        maximumMillis - elapsedMillis
                );

        boolean minimumReached =
                minimumMillis == null
                        || elapsedMillis >= minimumMillis;

        boolean maximumReached =
                maximumMillis != null
                        && elapsedMillis >= maximumMillis;

        StintStatus status = determineStatus(
                race.getStatus(),
                inPit,
                elapsedMillis,
                minimumMillis,
                maximumMillis
        );

        int kartNumber = inPit

                ? activePitStop.incomingKartNumber()

                : team.getKartNumber();

        return new StintStatusDto(
                true,
                team.getId(),
                team.getName(),
                kartNumber,
                stintNumber,
                stintStartTime,
                elapsedMillis,
                minimumMillis,
                maximumMillis,
                remainingToMinimumMillis,
                remainingToMaximumMillis,
                minimumReached,
                maximumReached,
                inPit,
                status
        );
    }

    private StintStatus determineStatus(
            RaceStatus raceStatus,
            boolean inPit,
            long elapsedMillis,
            Long minimumMillis,
            Long maximumMillis) {

        if (raceStatus == RaceStatus.NOT_STARTED) {

            return StintStatus.NOT_STARTED;
        }

        if (raceStatus == RaceStatus.FINISHED) {

            return StintStatus.FINISHED;
        }

        if (inPit) {

            return StintStatus.IN_PIT;
        }

        if (maximumMillis != null) {

            long remaining =
                    maximumMillis - elapsedMillis;

            if (remaining < 0) {

                return StintStatus.MAXIMUM_EXCEEDED;
            }

            if (remaining == 0) {

                return StintStatus.MAXIMUM_REACHED;
            }

            if (remaining <= ONE_MINUTE_MILLIS) {

                return StintStatus.ONE_MINUTE_REMAINING;
            }

            if (remaining <= TWO_MINUTES_MILLIS) {

                return StintStatus.TWO_MINUTES_REMAINING;
            }
        }

        if (minimumMillis != null
                && elapsedMillis < minimumMillis) {

            return StintStatus.BELOW_MINIMUM;
        }

        return StintStatus.WITHIN_LIMITS;
    }

    private StintStatusDto hiddenStatus() {

        return new StintStatusDto(
                false,
                null,
                null,
                null,
                0,
                0L,
                0L,
                null,
                null,
                null,
                null,
                false,
                false,
                false,
                StintStatus.HIDDEN
        );
    }
}