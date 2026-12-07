package com.kartingengineer.app.simulation;

public class SimulationConfig {

    private final int teamCount;
    private final int raceDurationMinutes;
    private final long minLapTimeMillis;
    private final long maxLapTimeMillis;
    private final int simulationSpeed;
    private final long randomSeed;

    public SimulationConfig(
            int teamCount,
            int raceDurationMinutes,
            long minLapTimeMillis,
            long maxLapTimeMillis,
            int simulationSpeed,
            long randomSeed) {

        if (teamCount < 1 ||
                raceDurationMinutes < 1 ||
                minLapTimeMillis < 1 ||
                maxLapTimeMillis < minLapTimeMillis ||
                simulationSpeed < 1) {

            throw new IllegalArgumentException(
                    "Invalid simulation configuration"
            );
        }

        this.teamCount = teamCount;
        this.raceDurationMinutes = raceDurationMinutes;
        this.minLapTimeMillis = minLapTimeMillis;
        this.maxLapTimeMillis = maxLapTimeMillis;
        this.simulationSpeed = simulationSpeed;
        this.randomSeed = randomSeed;
    }

    public int getTeamCount() {
        return teamCount;
    }

    public int getRaceDurationMinutes() {
        return raceDurationMinutes;
    }

    public long getMinLapTimeMillis() {
        return minLapTimeMillis;
    }

    public long getMaxLapTimeMillis() {
        return maxLapTimeMillis;
    }

    public int getSimulationSpeed() {
        return simulationSpeed;
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public long getRaceDurationMillis() {
        return raceDurationMinutes * 60_000L;
    }
}
