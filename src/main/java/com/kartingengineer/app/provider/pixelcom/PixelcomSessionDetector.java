package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveTimingEntry;

import java.util.HashMap;
import java.util.Map;

public final class PixelcomSessionDetector {

    private static final long MINIMUM_TIME_DROP_MILLIS =
            30000L;

    private static final int MINIMUM_LAP_DROP = 2;

    private static final int MINIMUM_COMPARABLE_PARTICIPANTS = 2;

    private static final double REQUIRED_RESET_RATIO = 0.75;

    private PixelcomSessionDetector() {
    }

    public enum Result {

        SAME_SESSION,

        NEW_SESSION,

        UNCERTAIN
    }

    public static Result detect(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        if (previous == null || current == null) {

            return Result.UNCERTAIN;
        }

        if (current.receivedAt() == null
                || previous.receivedAt() == null
                || !current.receivedAt().isAfter(
                previous.receivedAt()
        )) {

            return Result.UNCERTAIN;
        }

        String previousName =
                normalizeName(previous.sessionName());

        String currentName =
                normalizeName(current.sessionName());

        if (previousName != null
                && currentName != null
                && !previousName.equals(currentName)) {

            return Result.NEW_SESSION;
        }

        if (previous.entries().isEmpty()
                || current.entries().isEmpty()) {

            return Result.UNCERTAIN;
        }

        Long previousElapsed =
                previous.elapsedTimeMillis();

        Long currentElapsed =
                current.elapsedTimeMillis();

        boolean timeAvailable =
                previousElapsed != null
                        && currentElapsed != null
                        && previousElapsed >= 0
                        && currentElapsed >= 0;

        boolean significantTimeDrop =
                timeAvailable
                        && previousElapsed - currentElapsed
                        >= MINIMUM_TIME_DROP_MILLIS;

        LapComparison comparison =
                compareLaps(previous, current);

        boolean widespreadLapReset =
                comparison.comparableParticipants()
                        >= MINIMUM_COMPARABLE_PARTICIPANTS

                        && comparison.resetRatio()
                        >= REQUIRED_RESET_RATIO;

        if (significantTimeDrop
                && widespreadLapReset) {

            return Result.NEW_SESSION;
        }

        if (significantTimeDrop
                || widespreadLapReset) {

            return Result.UNCERTAIN;
        }

        if (previousName == null
                || currentName == null
                || !timeAvailable
                || comparison.comparableParticipants() == 0) {

            return Result.UNCERTAIN;
        }

        if (currentElapsed < previousElapsed) {

            return Result.UNCERTAIN;
        }

        return Result.SAME_SESSION;
    }

    private static LapComparison compareLaps(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        Map<String, Integer> previousLaps =
                extractLaps(previous);

        Map<String, Integer> currentLaps =
                extractLaps(current);

        int comparableParticipants = 0;

        int resetParticipants = 0;

        for (Map.Entry<String, Integer> entry :
                currentLaps.entrySet()) {

            Integer oldLaps =
                    previousLaps.get(entry.getKey());

            Integer newLaps =
                    entry.getValue();

            if (oldLaps == null) {

                continue;
            }

            comparableParticipants++;

            boolean lapCountDropped =
                    oldLaps - newLaps >= MINIMUM_LAP_DROP;

            boolean returnedNearStart =
                    newLaps <= 1;

            if (lapCountDropped
                    && returnedNearStart) {

                resetParticipants++;
            }
        }

        return new LapComparison(
                comparableParticipants,
                resetParticipants
        );
    }

    private static Map<String, Integer> extractLaps(
            LiveRaceSnapshot snapshot) {

        Map<String, Integer> laps =
                new HashMap<>();

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            String participantId =
                    entry.participantId();

            Integer totalLaps =
                    entry.totalLaps();

            if (participantId == null
                    || participantId.isBlank()
                    || totalLaps == null
                    || totalLaps < 0) {

                continue;
            }

            laps.put(
                    participantId,
                    totalLaps
            );
        }

        return laps;
    }

    private static String normalizeName(String name) {

        if (name == null || name.isBlank()) {

            return null;
        }

        return name.strip();
    }

    private record LapComparison(

            int comparableParticipants,

            int resetParticipants

    ) {

        double resetRatio() {

            if (comparableParticipants == 0) {

                return 0.0;
            }

            return (double) resetParticipants
                    / comparableParticipants;
        }
    }
}