package com.kartingengineer.app.simulation;

public class LapEvent implements Comparable<LapEvent> {

    private final int teamId;
    private final int lapNumber;
    private final long lapTimeMillis;
    private final long completionTimeMillis;

    public LapEvent(int teamId,
                    int lapNumber,
                    long lapTimeMillis,
                    long completionTimeMillis) {

        this.teamId = teamId;
        this.lapNumber = lapNumber;
        this.lapTimeMillis = lapTimeMillis;
        this.completionTimeMillis = completionTimeMillis;
    }

    public int getTeamId() {
        return teamId;
    }

    public int getLapNumber() {
        return lapNumber;
    }

    public long getLapTimeMillis() {
        return lapTimeMillis;
    }

    public long getCompletionTimeMillis() {
        return completionTimeMillis;
    }

    @Override
    public int compareTo(LapEvent other) {

        int result = Long.compare(
                this.completionTimeMillis,
                other.completionTimeMillis
        );

        if (result == 0) {
            return Integer.compare(this.teamId, other.teamId);
        }

        return result;
    }
}