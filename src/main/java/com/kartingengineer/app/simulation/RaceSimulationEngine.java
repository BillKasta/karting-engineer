package com.kartingengineer.app.simulation;

import com.kartingengineer.app.model.Lap;
import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.model.TeamStatus;
import com.kartingengineer.app.provider.TimingDataProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;

public class RaceSimulationEngine implements TimingDataProvider {

    private static final int MAX_PIT_EXTRA_MILLIS = 4000;

    private final SimulationConfig config;

    private final SimulationClock clock;

    private LapTimeGenerator lapTimeGenerator;

    private Random pitRandom;

    private Race race;

    private final List<Lap> completedLaps =
            new ArrayList<>();

    private final PriorityQueue<LapEvent> eventQueue =
            new PriorityQueue<>();

    private final Map<Integer, Team> teamsById =
            new HashMap<>();

    private final Map<Integer, Long> teamBasePaces =
            new HashMap<>();

    private final Map<Integer, Long> kartPaceOffsets =
            new HashMap<>();

    private final Map<Integer, PitStop> activePitStops =
            new HashMap<>();

    private final List<PitStop> pitStopHistory =
            new ArrayList<>();

    public RaceSimulationEngine(SimulationConfig config) {

        this.config = config;

        this.clock = new SimulationClock(
                config.getSimulationSpeed()
        );

        initializeRace();
    }

    private void initializeRace() {

        clock.reset();

        completedLaps.clear();
        eventQueue.clear();
        teamsById.clear();
        teamBasePaces.clear();
        kartPaceOffsets.clear();
        activePitStops.clear();
        pitStopHistory.clear();

        lapTimeGenerator = new LapTimeGenerator(config);

        pitRandom = new Random(
                config.getRandomSeed() + 1
        );

        List<Team> teams = new ArrayList<>();

        for (int i = 1; i <= config.getTeamCount(); i++) {

            Team team = new Team(
                    i,
                    "Team " + i,
                    i
            );

            teams.add(team);

            teamsById.put(i, team);

            long basePace =
                    lapTimeGenerator.generateBasePace();

            teamBasePaces.put(i, basePace);
        }

        race = new Race(
                1,
                "Endurance Simulation",
                config.getRaceDurationMillis(),
                teams
        );

        for (Team team : teams) {

            scheduleNextLap(team.getId(), 1, 0);
        }
    }

    public synchronized void configureKartPaces(
            Map<Integer, Long> paceOffsets) {

        if (race.getStatus() != RaceStatus.NOT_STARTED) {

            throw new IllegalStateException(
                    "Race has already started"
            );
        }

        for (Team team : race.getTeams()) {

            if (!paceOffsets.containsKey(
                    team.getKartNumber())) {

                throw new IllegalArgumentException(
                        "Missing kart pace"
                );
            }
        }

        kartPaceOffsets.clear();

        kartPaceOffsets.putAll(paceOffsets);

        eventQueue.clear();

        for (Team team : race.getTeams()) {

            scheduleNextLap(
                    team.getId(),
                    1,
                    0
            );
        }
    }

    private void scheduleNextLap(
            int teamId,
            int lapNumber,
            long previousCompletionTime) {

        Team team = teamsById.get(teamId);

        long teamBasePace =
                teamBasePaces.get(teamId);

        long kartOffset =
                kartPaceOffsets.getOrDefault(
                        team.getKartNumber(),
                        0L
                );

        long combinedPace =
                teamBasePace + kartOffset;

        long lapTime =
                lapTimeGenerator.generateLapTime(
                        combinedPace
                );

        long completionTime =
                previousCompletionTime + lapTime;

        LapEvent event = new LapEvent(
                teamId,
                lapNumber,
                lapTime,
                completionTime
        );

        eventQueue.add(event);
    }

    public synchronized void update() {

        if (race.getStatus() != RaceStatus.RUNNING) {

            return;
        }

        long elapsedTime = Math.min(

                clock.getElapsedTimeMillis(),

                race.getDurationMillis()
        );

        processEvents(elapsedTime);

        race.setElapsedTimeMillis(elapsedTime);

        if (elapsedTime >= race.getDurationMillis()) {

            clock.pause();

            race.setStatus(RaceStatus.FINISHED);
        }
    }

    private void processEvents(long elapsedTime) {

        while (!eventQueue.isEmpty()
                && eventQueue.peek()
                .getCompletionTimeMillis()
                <= elapsedTime) {

            LapEvent event = eventQueue.poll();

            Team team =
                    teamsById.get(event.getTeamId());

            PitStop activePitStop =
                    activePitStops.get(team.getId());

            boolean isPitLap =
                    activePitStop != null;

            int lapKartNumber = isPitLap

                    ? activePitStop.incomingKartNumber()

                    : team.getKartNumber();

            Lap lap = new Lap(

                    event.getTeamId(),

                    event.getLapNumber(),

                    lapKartNumber,

                    event.getLapTimeMillis(),

                    event.getCompletionTimeMillis(),

                    isPitLap
            );

            completedLaps.add(lap);

            if (isPitLap) {

                completePitStop(
                        team,
                        lap,
                        activePitStop
                );
            }

            scheduleNextLap(

                    event.getTeamId(),

                    event.getLapNumber() + 1,

                    event.getCompletionTimeMillis()
            );
        }
    }

    public synchronized PitStop beginPitStop(
            int teamId,
            int laneNumber,
            int newKartNumber,
            int minimumPitSeconds) {

        if (race.getStatus() != RaceStatus.RUNNING) {

            throw new IllegalStateException(
                    "Race must be running"
            );
        }

        if (minimumPitSeconds <= 0) {

            throw new IllegalArgumentException(
                    "Minimum pit time must be positive"
            );
        }

        Team team = teamsById.get(teamId);

        if (team == null) {

            throw new IllegalArgumentException(
                    "Team not found: " + teamId
            );
        }

        if (team.getStatus() == TeamStatus.IN_PIT
                || activePitStops.containsKey(teamId)) {

            throw new IllegalStateException(
                    "Team is already in pit"
            );
        }

        if (!kartPaceOffsets.containsKey(newKartNumber)) {

            throw new IllegalStateException(
                    "New kart has not been initialized"
            );
        }

        boolean kartAlreadyAssigned =
                teamsById.values()
                        .stream()
                        .anyMatch(existingTeam ->

                                existingTeam.getKartNumber()
                                        == newKartNumber
                        );

        if (kartAlreadyAssigned) {

            throw new IllegalStateException(
                    "Kart is already assigned to a team"
            );
        }

        LapEvent currentLap = eventQueue.stream()

                .filter(event ->
                        event.getTeamId() == teamId
                )

                .findFirst()

                .orElseThrow(() ->
                        new IllegalStateException(
                                "Current lap not found"
                        )
                );

        long lapStartTime =

                currentLap.getCompletionTimeMillis()

                        - currentLap.getLapTimeMillis();

        long currentRaceTime =
                race.getElapsedTimeMillis();

        long minimumPitMillis =
                minimumPitSeconds * 1000L;

        long extraPitMillis =
                pitRandom.nextInt(
                        MAX_PIT_EXTRA_MILLIS + 1
                );

        long targetPitLapTime =
                minimumPitMillis + extraPitMillis;

        long elapsedCurrentLap =
                currentRaceTime - lapStartTime;

        long pitLapTime = Math.max(

                targetPitLapTime,

                Math.max(
                        currentLap.getLapTimeMillis(),
                        elapsedCurrentLap + 1000L
                )
        );

        long pitCompletionTime =
                lapStartTime + pitLapTime;

        LapEvent pitLapEvent = new LapEvent(

                teamId,

                currentLap.getLapNumber(),

                pitLapTime,

                pitCompletionTime
        );

        PitStop pitStop = new PitStop(

                teamId,

                laneNumber,

                team.getKartNumber(),

                newKartNumber,

                currentLap.getLapNumber(),

                lapStartTime,

                currentRaceTime,

                null,

                null
        );

        eventQueue.remove(currentLap);

        eventQueue.add(pitLapEvent);

        team.setKartNumber(newKartNumber);

        team.setStatus(TeamStatus.IN_PIT);

        activePitStops.put(teamId, pitStop);

        pitStopHistory.add(pitStop);

        return pitStop;
    }

    private void completePitStop(
            Team team,
            Lap lap,
            PitStop activePitStop) {

        PitStop completedPitStop = new PitStop(

                activePitStop.teamId(),

                activePitStop.laneNumber(),

                activePitStop.incomingKartNumber(),

                activePitStop.outgoingKartNumber(),

                activePitStop.lapNumber(),

                activePitStop.lapStartRaceTimeMillis(),

                activePitStop.entryRaceTimeMillis(),

                lap.getRaceTimeMillis(),

                lap.getLapTimeMillis()
        );

        int historyIndex =
                pitStopHistory.indexOf(activePitStop);

        if (historyIndex >= 0) {

            pitStopHistory.set(
                    historyIndex,
                    completedPitStop
            );
        }

        activePitStops.remove(team.getId());

        team.setStatus(TeamStatus.ON_TRACK);
    }

    public synchronized List<PitStop> getPitStopHistory() {

        return List.copyOf(pitStopHistory);
    }

    public synchronized PitStop getActivePitStop(int teamId) {

        return activePitStops.get(teamId);
    }

    public synchronized void start() {

        if (race.getStatus() == RaceStatus.NOT_STARTED) {

            clock.start();

            race.setStatus(RaceStatus.RUNNING);
        }
    }

    public synchronized void pause() {

        if (race.getStatus() == RaceStatus.RUNNING) {

            clock.pause();

            update();

            if (race.getStatus() != RaceStatus.FINISHED) {

                race.setStatus(RaceStatus.PAUSED);
            }
        }
    }

    public synchronized void resume() {

        if (race.getStatus() == RaceStatus.PAUSED) {

            clock.resume();

            race.setStatus(RaceStatus.RUNNING);
        }
    }

    public synchronized void reset() {

        initializeRace();
    }

    public synchronized void setSimulationSpeed(int speed) {

        clock.setSpeedMultiplier(speed);

        update();
    }

    public synchronized int getSimulationSpeed() {

        return clock.getSpeedMultiplier();
    }

    @Override
    public synchronized Race getRace() {

        List<Team> teamCopies = race.getTeams()

                .stream()

                .map(team -> {

                    Team copy = new Team(

                            team.getId(),

                            team.getName(),

                            team.getKartNumber()
                    );

                    copy.setStatus(team.getStatus());

                    return copy;
                })

                .toList();

        Race snapshot = new Race(

                race.getId(),

                race.getName(),

                race.getDurationMillis(),

                teamCopies
        );

        snapshot.setElapsedTimeMillis(
                race.getElapsedTimeMillis()
        );

        snapshot.setStatus(race.getStatus());

        return snapshot;
    }

    @Override
    public synchronized List<Lap> getAllLaps() {

        return List.copyOf(completedLaps);
    }

    @Override
    public synchronized List<Lap> getTeamLaps(int teamId) {

        return completedLaps.stream()

                .filter(lap ->
                        lap.getTeamId() == teamId
                )

                .toList();
    }

    @Override
    public String getProviderName() {

        return "Simulation Provider";
    }
}