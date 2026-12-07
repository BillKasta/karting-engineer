package com.kartingengineer.app.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class PitLane {

    private final int laneNumber;

    private final Deque<Kart> kartQueue =
            new ArrayDeque<>();

    public PitLane(int laneNumber) {

        if (laneNumber < 1 || laneNumber > 10) {

            throw new IllegalArgumentException(
                    "Pit lane number must be between 1 and 10"
            );
        }

        this.laneNumber = laneNumber;
    }

    public int getLaneNumber() {

        return laneNumber;
    }

    public void addKart(Kart kart) {

        if (kart == null) {

            throw new IllegalArgumentException(
                    "Kart cannot be null"
            );
        }

        boolean alreadyExists = kartQueue.stream()
                .anyMatch(existingKart ->
                        existingKart.getKartNumber()
                                == kart.getKartNumber()
                );

        if (alreadyExists) {

            throw new IllegalArgumentException(
                    "Kart already exists in this lane"
            );
        }

        kartQueue.addLast(kart);
    }

    public Kart getNextKart() {

        return kartQueue.peekFirst();
    }

    public Kart releaseNextKart() {

        if (kartQueue.isEmpty()) {

            throw new IllegalStateException(
                    "Pit lane is empty"
            );
        }

        return kartQueue.removeFirst();
    }

    public List<Kart> getKarts() {

        return List.copyOf(kartQueue);
    }

    public int getKartCount() {

        return kartQueue.size();
    }

    public boolean isEmpty() {

        return kartQueue.isEmpty();
    }
}
