package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.provider.TimingDataProvider;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MyTeamService {

    private final TimingProviderManager
            timingProviderManager;

    private Integer selectedTeamId;

    public MyTeamService(
            TimingProviderManager timingProviderManager) {

        this.timingProviderManager =
                timingProviderManager;
    }

    public MyTeamDto selectTeam(int teamId) {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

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

            selectedTeamId = teamId;

            return new MyTeamDto(

                    true,

                    team.getId(),

                    team.getName(),

                    team.getKartNumber()
            );
        }
    }

    public MyTeamDto getMyTeam() {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            if (selectedTeamId == null) {

                return emptySelection();
            }

            Race race = provider.getRace();

            Team team = race.getTeams()

                    .stream()

                    .filter(existingTeam ->
                            existingTeam.getId()
                                    == selectedTeamId
                    )

                    .findFirst()

                    .orElse(null);

            if (team == null) {

                selectedTeamId = null;

                return emptySelection();
            }

            return new MyTeamDto(

                    true,

                    team.getId(),

                    team.getName(),

                    team.getKartNumber()
            );
        }
    }

    public void clearSelection() {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            selectedTeamId = null;
        }
    }

    private MyTeamDto emptySelection() {

        return new MyTeamDto(

                false,

                null,

                null,

                null
        );
    }
}