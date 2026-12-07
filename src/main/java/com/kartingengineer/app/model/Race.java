package com.kartingengineer.app.model;

import java.util.List;

public class Race {

    private final int id;
    private final String name;
    private final long durationMillis;
    private final List<Team> teams;

    private long elapsedTimeMillis;
    private RaceStatus status;

    public Race(int id, String name, long durationMillis,
                List<Team> teams) {

        this.id = id;
        this.name = name;
        this.durationMillis = durationMillis;
        this.teams = List.copyOf(teams);

        this.elapsedTimeMillis = 0;
        this.status = RaceStatus.NOT_STARTED;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public long getDurationMillis() {
        return durationMillis;
    }

    public List<Team> getTeams() {
        return teams;
    }

    public long getElapsedTimeMillis() {
        return elapsedTimeMillis;
    }

    public void setElapsedTimeMillis(long elapsedTimeMillis) {
        this.elapsedTimeMillis = elapsedTimeMillis;
    }

    public RaceStatus getStatus() {
        return status;
    }

    public void setStatus(RaceStatus status) {
        this.status = status;
    }

    public long getRemainingTimeMillis() {
        return Math.max(0, durationMillis - elapsedTimeMillis);
    }
}
