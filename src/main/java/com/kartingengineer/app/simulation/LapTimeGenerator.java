package com.kartingengineer.app.simulation;

import java.util.Random;

public class LapTimeGenerator {

    private final Random random;

    private final long minLapTimeMillis;
    private final long maxLapTimeMillis;

    public LapTimeGenerator(SimulationConfig config) {

        this.random = new Random(config.getRandomSeed());

        this.minLapTimeMillis =
                config.getMinLapTimeMillis();

        this.maxLapTimeMillis =
                config.getMaxLapTimeMillis();
    }

    public long generateBasePace() {

        return minLapTimeMillis +
                random.nextLong(
                        maxLapTimeMillis - minLapTimeMillis + 1
                );
    }

    public long generateLapTime(long basePaceMillis) {

        double variation = random.nextGaussian() * 200;

        long lapTime =
                basePaceMillis + Math.round(variation);

        return Math.max(
                minLapTimeMillis,
                Math.min(maxLapTimeMillis, lapTime)
        );
    }
}
