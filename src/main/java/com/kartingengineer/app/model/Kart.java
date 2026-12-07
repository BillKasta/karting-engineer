package com.kartingengineer.app.model;

import java.util.ArrayList;
import java.util.List;

public class Kart {

    private final int kartNumber;

    private final long paceOffsetMillis;

    private final List<KartStint> stintHistory =
            new ArrayList<>();

    public Kart(
            int kartNumber,
            long paceOffsetMillis) {

        if (kartNumber <= 0) {

            throw new IllegalArgumentException(
                    "Kart number must be positive"
            );
        }

        this.kartNumber = kartNumber;

        this.paceOffsetMillis = paceOffsetMillis;
    }

    public int getKartNumber() {

        return kartNumber;
    }

    public long getPaceOffsetMillis() {

        return paceOffsetMillis;
    }

    public List<KartStint> getStintHistory() {

        return List.copyOf(stintHistory);
    }

    public void addStint(KartStint stint) {

        if (stint == null
                || stint.kartNumber() != kartNumber) {

            throw new IllegalArgumentException(
                    "Invalid kart stint"
            );
        }

        stintHistory.add(stint);
    }

    public KartStint getLastStint() {

        if (stintHistory.isEmpty()) {

            return null;
        }

        return stintHistory.getLast();
    }

    public Long getLastBestLapMillis() {

        KartStint lastStint = getLastStint();

        if (lastStint == null) {

            return null;
        }

        return lastStint.bestLapMillis();
    }

    public Double getLastAverageLapMillis() {

        KartStint lastStint = getLastStint();

        if (lastStint == null) {

            return null;
        }

        return lastStint.averageLapMillis();
    }
}
