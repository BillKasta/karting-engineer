package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveSessionStatus;
import com.kartingengineer.app.provider.common.LiveTimingEntry;
import com.kartingengineer.app.provider.common.TimingProviderType;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class RaceFacerSessionDetector {

    private static final long MINIMUM_TIME_INCREASE_MILLIS =
            30000L;

    private static final int MINIMUM_LAP_DROP = 2;

    private static final int MINIMUM_PARTICIPANTS = 2;

    private static final int MAXIMUM_START_LAPS = 1;

    private static final double REQUIRED_RESET_RATIO = 0.75;

    private RaceFacerSessionDetector() {
    }

    public enum Result {

        SAME_SESSION,

        NEW_SESSION,

        UNCERTAIN
    }

    // ==================================================
    // SESSION DETECTION
    // ==================================================

    public static Result detect(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        if (!isUsableSnapshot(previous)
                || !isUsableSnapshot(current)) {

            return Result.UNCERTAIN;
        }

        if (!current.receivedAt().isAfter(
                previous.receivedAt()
        )) {

            return Result.UNCERTAIN;
        }

        String previousName =
                normalizeName(previous.sessionName());

        String currentName =
                normalizeName(current.sessionName());

        boolean nameChanged =
                previousName != null
                        && currentName != null
                        && !previousName.equals(currentName);

        Long previousRemaining =
                previous.remainingTimeMillis();

        Long currentRemaining =
                current.remainingTimeMillis();

        boolean timeAvailable =
                previousRemaining != null
                        && currentRemaining != null
                        && previousRemaining >= 0
                        && currentRemaining >= 0;

        boolean timeIncreased =
                timeAvailable
                        && currentRemaining > previousRemaining;

        boolean significantTimeIncrease =
                timeAvailable
                        && currentRemaining - previousRemaining
                        >= MINIMUM_TIME_INCREASE_MILLIS;

        LapComparison comparison =
                compareParticipants(previous, current);

        boolean widespreadLapReset =
                comparison.comparableParticipants()
                        >= MINIMUM_PARTICIPANTS

                        && comparison.resetRatio()
                        >= REQUIRED_RESET_RATIO

                        && comparison.resetCoverage()
                        >= REQUIRED_RESET_RATIO;

        boolean nearRaceStart =
                comparison.currentParticipants()
                        >= MINIMUM_PARTICIPANTS

                        && comparison.startRatio()
                        >= REQUIRED_RESET_RATIO;

        boolean rosterReplaced =
                comparison.previousParticipants()
                        >= MINIMUM_PARTICIPANTS

                        && comparison.currentParticipants()
                        >= MINIMUM_PARTICIPANTS

                        && comparison.comparableParticipants() == 0;

        boolean previousFinished =
                previous.sessionStatus()
                        == LiveSessionStatus.FINISHED;

        boolean currentStarting =
                current.sessionStatus()
                        == LiveSessionStatus.WAITING

                        || current.sessionStatus()
                        == LiveSessionStatus.RUNNING;

        boolean finishedToStart =
                previousFinished && currentStarting;

        // ==============================================
        // STRONG RESET EVIDENCE
        // ==============================================

        if (widespreadLapReset
                && nearRaceStart
                && currentStarting
                && (significantTimeIncrease
                || finishedToStart)) {

            return Result.NEW_SESSION;
        }

        // ==============================================
        // NEW PARTICIPANT ROSTER
        // ==============================================

        if (rosterReplaced
                && nearRaceStart
                && currentStarting
                && significantTimeIncrease
                && (nameChanged || previousFinished)) {

            return Result.NEW_SESSION;
        }

        // ==============================================
        // UNCERTAIN SESSION
        // ==============================================

        if (nameChanged
                || timeIncreased
                || widespreadLapReset
                || finishedToStart) {

            return Result.UNCERTAIN;
        }

        if (previousName == null
                || currentName == null
                || !timeAvailable
                || comparison.comparableParticipants() == 0) {

            return Result.UNCERTAIN;
        }

        if (comparison.resetParticipants() > 0
                && comparison.comparableParticipants()
                < MINIMUM_PARTICIPANTS) {

            return Result.UNCERTAIN;
        }

        if (previous.sessionType() != current.sessionType()) {

            return Result.UNCERTAIN;
        }

        if (previous.sessionStatus()
                == LiveSessionStatus.RUNNING

                && current.sessionStatus()
                == LiveSessionStatus.WAITING) {

            return Result.UNCERTAIN;
        }

        if (current.sessionStatus() == null
                || current.sessionStatus()
                == LiveSessionStatus.UNKNOWN) {

            return Result.UNCERTAIN;
        }

        return Result.SAME_SESSION;
    }

    // ==================================================
    // SNAPSHOT VALIDATION
    // ==================================================

    private static boolean isUsableSnapshot(
            LiveRaceSnapshot snapshot) {

        return snapshot != null

                && snapshot.providerType()
                == TimingProviderType.RACEFACER

                && snapshot.receivedAt() != null

                && snapshot.entries() != null

                && !snapshot.entries().isEmpty();
    }

    // ==================================================
    // PARTICIPANT COMPARISON
    // ==================================================

    private static LapComparison compareParticipants(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        Map<String, Integer> previousLaps =
                extractLaps(previous);

        Map<String, Integer> currentLaps =
                extractLaps(current);

        int comparableParticipants = 0;

        int resetParticipants = 0;

        int participantsNearStart = 0;

        for (Map.Entry<String, Integer> entry :
                currentLaps.entrySet()) {

            Integer newLaps = entry.getValue();

            if (newLaps <= MAXIMUM_START_LAPS) {

                participantsNearStart++;
            }

            Integer oldLaps =
                    previousLaps.get(entry.getKey());

            if (oldLaps == null) {

                continue;
            }

            comparableParticipants++;

            boolean lapCountDropped =
                    oldLaps - newLaps >= MINIMUM_LAP_DROP;

            boolean returnedNearStart =
                    newLaps <= MAXIMUM_START_LAPS;

            if (lapCountDropped
                    && returnedNearStart) {

                resetParticipants++;
            }
        }

        return new LapComparison(

                previousLaps.size(),

                currentLaps.size(),

                comparableParticipants,

                resetParticipants,

                participantsNearStart
        );
    }

    // ==================================================
    // LAP EXTRACTION
    // ==================================================

    private static Map<String, Integer> extractLaps(
            LiveRaceSnapshot snapshot) {

        Map<String, Integer> laps = new HashMap<>();

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            if (entry == null) {

                continue;
            }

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

    // ==================================================
    // COMPARISON RESULT
    // ==================================================

    private record LapComparison(

            int previousParticipants,

            int currentParticipants,

            int comparableParticipants,

            int resetParticipants,

            int participantsNearStart

    ) {

        double resetRatio() {

            if (comparableParticipants == 0) {

                return 0.0;
            }

            return (double) resetParticipants
                    / comparableParticipants;
        }

        double resetCoverage() {

            int largestRoster = Math.max(
                    previousParticipants,
                    currentParticipants
            );

            if (largestRoster == 0) {

                return 0.0;
            }

            return (double) resetParticipants
                    / largestRoster;
        }

        double startRatio() {

            if (currentParticipants == 0) {

                return 0.0;
            }

            return (double) participantsNearStart
                    / currentParticipants;
        }
    }
}