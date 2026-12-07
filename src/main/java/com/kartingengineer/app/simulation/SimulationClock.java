package com.kartingengineer.app.simulation;

public class SimulationClock {

    private long startTimeNanos;
    private long accumulatedTimeNanos;

    private boolean running;
    private int speedMultiplier;

    public SimulationClock(int speedMultiplier) {

        validateSpeed(speedMultiplier);

        this.speedMultiplier = speedMultiplier;
        this.accumulatedTimeNanos = 0;
        this.running = false;
    }

    public synchronized void start() {

        if (!running) {

            startTimeNanos = System.nanoTime();
            running = true;
        }
    }

    public synchronized void pause() {

        if (running) {

            accumulatedTimeNanos = getElapsedTimeNanos();
            running = false;
        }
    }

    public synchronized void resume() {
        start();
    }

    public synchronized void reset() {

        running = false;
        accumulatedTimeNanos = 0;
        startTimeNanos = 0;
    }

    private long getElapsedTimeNanos() {

        if (!running) {
            return accumulatedTimeNanos;
        }

        long elapsedNanos =
                System.nanoTime() - startTimeNanos;

        return accumulatedTimeNanos
                + elapsedNanos * speedMultiplier;
    }

    public synchronized long getElapsedTimeMillis() {

        return getElapsedTimeNanos() / 1_000_000L;
    }

    public synchronized boolean isRunning() {

        return running;
    }

    public synchronized int getSpeedMultiplier() {

        return speedMultiplier;
    }

    public synchronized void setSpeedMultiplier(int speedMultiplier) {

        validateSpeed(speedMultiplier);

        if (running) {

            long now = System.nanoTime();

            accumulatedTimeNanos +=
                    (now - startTimeNanos) * this.speedMultiplier;

            startTimeNanos = now;
        }

        this.speedMultiplier = speedMultiplier;
    }

    private static void validateSpeed(int speed) {

        if (speed != 1 && speed != 2 &&
                speed != 5 && speed != 10) {

            throw new IllegalArgumentException(
                    "Allowed speeds: 1, 2, 5, 10"
            );
        }
    }
}