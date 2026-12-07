package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.TimingRow;
import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.Team;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class TimingService {

    public List<TimingRow> calculateStandings(
            Race race, List<Lap> allLaps) {

        List<TeamStatistics> statistics = new ArrayList<>();

        for (Team team : race.getTeams()) {

            List<Lap> teamLaps = allLaps.stream()
                    .filter(lap -> lap.getTeamId() == team.getId())
                    .sorted(Comparator.comparingInt(Lap::getLapNumber))
                    .toList();

            int totalLaps = teamLaps.size();

            Long lastLap = null;
            Long bestLap = null;

            long completionTime = 0;

            if (!teamLaps.isEmpty()) {

                Lap last = teamLaps.get(totalLaps - 1);

                lastLap = last.getLapTimeMillis();

                completionTime = last.getRaceTimeMillis();

                bestLap = teamLaps.stream()
                        .mapToLong(Lap::getLapTimeMillis)
                        .min()
                        .orElseThrow();
            }

            statistics.add(new TeamStatistics(
                    team,
                    totalLaps,
                    lastLap,
                    bestLap,
                    completionTime
            ));
        }

        statistics.sort(
                Comparator
                        .comparingInt(TeamStatistics::totalLaps)
                        .reversed()
                        .thenComparingLong(
                                TeamStatistics::completionTime
                        )
                        .thenComparingInt(
                                stat -> stat.team().getId()
                        )
        );

        List<TimingRow> standings = new ArrayList<>();

        if (statistics.isEmpty()) {
            return standings;
        }

        TeamStatistics leader = statistics.get(0);

        for (int i = 0; i < statistics.size(); i++) {

            TeamStatistics current = statistics.get(i);

            TeamStatistics previous =
                    i == 0 ? leader : statistics.get(i - 1);

            int gapLaps =
                    leader.totalLaps() - current.totalLaps();

            int intervalLaps =
                    previous.totalLaps() - current.totalLaps();

            Long gapMillis = null;
            Long intervalMillis = null;

            if (gapLaps == 0 && current.totalLaps() > 0) {

                gapMillis = current.completionTime()
                        - leader.completionTime();
            }

            if (intervalLaps == 0 && current.totalLaps() > 0) {

                intervalMillis = current.completionTime()
                        - previous.completionTime();
            }

            standings.add(new TimingRow(
                    i + 1,
                    current.team().getId(),
                    current.team().getName(),
                    current.team().getKartNumber(),
                    current.totalLaps(),
                    current.lastLap(),
                    current.bestLap(),
                    gapMillis,
                    gapLaps,
                    intervalMillis,
                    intervalLaps
            ));
        }

        return List.copyOf(standings);
    }

    private record TeamStatistics(
            Team team,
            int totalLaps,
            Long lastLap,
            Long bestLap,
            long completionTime
    ) {
    }
}
