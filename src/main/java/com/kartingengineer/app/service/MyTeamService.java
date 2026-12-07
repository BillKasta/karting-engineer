package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MyTeamService {

    private final SimulationService simulationService;

    private Integer selectedTeamId;

    public MyTeamService(
            SimulationService simulationService) {

        this.simulationService = simulationService;
    }

    public MyTeamDto selectTeam(int teamId) {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            Race race = engine.getRace();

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

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            if (selectedTeamId == null) {

                return emptySelection();
            }

            Race race = engine.getRace();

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

        synchronized (simulationService.getEngine()) {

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
