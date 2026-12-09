package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.dto.PitWarningDto;
import com.kartingengineer.app.dto.StintStatusDto;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.model.TeamStatus;
import com.kartingengineer.app.provider.TimingDataProvider;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PitWarningService {

    private final TimingProviderManager timingProviderManager;

    private final StintMonitoringService stintMonitoringService;

    private final MyTeamService myTeamService;

    public PitWarningService(
            TimingProviderManager timingProviderManager,
            StintMonitoringService stintMonitoringService,
            MyTeamService myTeamService) {

        this.timingProviderManager = timingProviderManager;

        this.stintMonitoringService =
                stintMonitoringService;

        this.myTeamService = myTeamService;
    }

    public PitWarningDto checkPitWarning(int teamId) {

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

            if (race.getStatus() != RaceStatus.RUNNING) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Race is not running"
                );
            }

            if (team.getStatus() == TeamStatus.IN_PIT) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Team is already in pit"
                );
            }

            MyTeamDto myTeam =
                    myTeamService.getMyTeam();

            boolean isMyTeam =
                    myTeam.selected()
                            && myTeam.teamId() == teamId;

            /*
             * No stint warnings for other teams.
             */

            if (!isMyTeam) {

                return new PitWarningDto(
                        false,
                        team.getId(),
                        team.getName(),
                        team.getKartNumber(),
                        0,
                        0L,
                        null,
                        0L,
                        "No warning required for other teams."
                );
            }

            StintStatusDto stint =
                    stintMonitoringService.getTeamStint(teamId);

            boolean warningRequired =
                    stint.visible()
                            && stint.minimumMillis() != null
                            && !stint.minimumReached();

            long remainingMillis = warningRequired

                    ? stint.remainingToMinimumMillis()

                    : 0L;

            String message = warningRequired

                    ? "Minimum stint time has not been reached. "
                    + "Actual pit entry may occur after "
                    + "the required time."

                    : "No minimum stint warning required.";

            return new PitWarningDto(
                    warningRequired,
                    team.getId(),
                    team.getName(),
                    team.getKartNumber(),
                    stint.stintNumber(),
                    stint.elapsedMillis(),
                    stint.minimumMillis(),
                    remainingMillis,
                    message
            );
        }
    }
}