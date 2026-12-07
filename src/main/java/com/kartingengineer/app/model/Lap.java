package com.kartingengineer.app.model;

public class Lap {

    private final int teamId;

    private final int lapNumber;

    private final int kartNumber;

    private final long lapTimeMillis;

    private final long raceTimeMillis;

    private final boolean pitLap;

    public Lap(
            int teamId,
            int lapNumber,
            int kartNumber,
            long lapTimeMillis,
            long raceTimeMillis) {

        this(
                teamId,
                lapNumber,
                kartNumber,
                lapTimeMillis,
                raceTimeMillis,
                false
        );
    }

    public Lap(
            int teamId,
            int lapNumber,
            int kartNumber,
            long lapTimeMillis,
            long raceTimeMillis,
            boolean pitLap) {

        this.teamId = teamId;

        this.lapNumber = lapNumber;

        this.kartNumber = kartNumber;

        this.lapTimeMillis = lapTimeMillis;

        this.raceTimeMillis = raceTimeMillis;

        this.pitLap = pitLap;
    }

    public int getTeamId() {

        return teamId;
    }

    public int getLapNumber() {

        return lapNumber;
    }

    public int getKartNumber() {

        return kartNumber;
    }

    public long getLapTimeMillis() {

        return lapTimeMillis;
    }

    public long getRaceTimeMillis() {

        return raceTimeMillis;
    }

    public boolean isPitLap() {

        return pitLap;
    }
}
