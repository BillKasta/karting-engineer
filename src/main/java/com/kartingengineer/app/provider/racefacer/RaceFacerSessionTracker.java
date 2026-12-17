package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveSessionStatus;
import com.kartingengineer.app.provider.common.LiveTimingEntry;
import com.kartingengineer.app.provider.common.TimingProviderType;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class RaceFacerSessionTracker {

    private LiveRaceSnapshot acceptedSnapshot;

    private LiveRaceSnapshot candidateSnapshot;

    private Instant lastObservedTimestamp;

    private String sessionId;

    // ==================================================
    // SNAPSHOT ACCEPTANCE
    // ==================================================

    public synchronized Optional<LiveRaceSnapshot> accept(
            LiveRaceSnapshot current) {

        if (!isUsableSnapshot(current)) {

            candidateSnapshot = null;

            return Optional.empty();
        }

        if (lastObservedTimestamp != null
                && !current.receivedAt().isAfter(
                lastObservedTimestamp
        )) {

            return Optional.empty();
        }

        lastObservedTimestamp = current.receivedAt();

        // First valid snapshot of the connection.

        if (acceptedSnapshot == null) {

            return startSession(current);
        }

        RaceFacerSessionDetector.Result result =
                RaceFacerSessionDetector.detect(
                        acceptedSnapshot,
                        current
                );

        // ==============================================
        // SAME SESSION
        // ==============================================

        if (result ==
                RaceFacerSessionDetector.Result.SAME_SESSION) {

            candidateSnapshot = null;

            return publish(current);
        }

        // ==============================================
        // CANDIDATE CONFIRMATION
        // ==============================================

        if (candidateSnapshot != null) {

            if (isCandidateConfirmed(
                    candidateSnapshot,
                    current
            )) {

                return startSession(current);
            }

            RaceFacerSessionDetector.Result candidateResult =
                    RaceFacerSessionDetector.detect(
                            candidateSnapshot,
                            current
                    );

            if (candidateResult ==
                    RaceFacerSessionDetector.Result.SAME_SESSION

                    && hasConsistentLapCounts(
                    candidateSnapshot,
                    current
            )) {

                // Consistent data without confirmed progress.
                // Keep waiting for further evidence.

                return Optional.empty();
            }
        }

        // ==============================================
        // NEW SESSION CANDIDATE
        // ==============================================

        if (result ==
                RaceFacerSessionDetector.Result.NEW_SESSION) {

            candidateSnapshot = current;

            return Optional.empty();
        }

        // ==============================================
        // UNCERTAIN SESSION
        // ==============================================

        candidateSnapshot = null;

        return Optional.empty();
    }

    // ==================================================
    // CANDIDATE CONFIRMATION
    // ==================================================

    private boolean isCandidateConfirmed(
            LiveRaceSnapshot candidate,
            LiveRaceSnapshot current) {

        if (!current.receivedAt().isAfter(
                candidate.receivedAt()
        )) {

            return false;
        }

        if (!Objects.equals(
                normalizeName(candidate.sessionName()),
                normalizeName(current.sessionName())
        )) {

            return false;
        }

        if (current.sessionStatus()
                != LiveSessionStatus.RUNNING) {

            return false;
        }

        if (RaceFacerSessionDetector.detect(
                candidate,
                current
        ) != RaceFacerSessionDetector.Result.SAME_SESSION) {

            return false;
        }

        if (!hasConsistentLapCounts(
                candidate,
                current
        )) {

            return false;
        }

        boolean timeProgressed =
                hasRemainingTimeProgress(
                        candidate,
                        current
                );

        boolean lapsProgressed =
                hasLapProgress(
                        candidate,
                        current
                );

        return timeProgressed || lapsProgressed;
    }

    // ==================================================
    // REMAINING TIME PROGRESS
    // ==================================================

    private boolean hasRemainingTimeProgress(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        Long previousRemaining =
                previous.remainingTimeMillis();

        Long currentRemaining =
                current.remainingTimeMillis();

        return previousRemaining != null

                && currentRemaining != null

                && previousRemaining >= 0

                && currentRemaining >= 0

                && currentRemaining < previousRemaining;
    }

    // ==================================================
    // LAP COUNT CONSISTENCY
    // ==================================================

    private boolean hasConsistentLapCounts(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        Map<String, Integer> previousLaps =
                extractLaps(previous);

        Map<String, Integer> currentLaps =
                extractLaps(current);

        int comparableParticipants = 0;

        for (Map.Entry<String, Integer> entry :
                currentLaps.entrySet()) {

            Integer oldLaps =
                    previousLaps.get(entry.getKey());

            if (oldLaps == null) {

                continue;
            }

            comparableParticipants++;

            if (entry.getValue() < oldLaps) {

                return false;
            }
        }

        return comparableParticipants >= 2

                && comparableParticipants * 4L
                >= Math.max(
                previousLaps.size(),
                currentLaps.size()
        ) * 3L;
    }

    // ==================================================
    // LAP PROGRESS
    // ==================================================

    private boolean hasLapProgress(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        Map<String, Integer> previousLaps =
                extractLaps(previous);

        Map<String, Integer> currentLaps =
                extractLaps(current);

        for (Map.Entry<String, Integer> entry :
                currentLaps.entrySet()) {

            Integer oldLaps =
                    previousLaps.get(entry.getKey());

            if (oldLaps != null
                    && entry.getValue() > oldLaps) {

                return true;
            }
        }

        return false;
    }

    // ==================================================
    // LAP EXTRACTION
    // ==================================================

    private Map<String, Integer> extractLaps(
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

    // ==================================================
    // SNAPSHOT VALIDATION
    // ==================================================

    private boolean isUsableSnapshot(
            LiveRaceSnapshot snapshot) {

        return snapshot != null

                && snapshot.providerType()
                == TimingProviderType.RACEFACER

                && snapshot.receivedAt() != null

                && snapshot.entries() != null

                && !snapshot.entries().isEmpty()

                && normalizeName(snapshot.sessionName()) != null;
    }

    private String normalizeName(String name) {

        if (name == null || name.isBlank()) {

            return null;
        }

        return name.strip();
    }

    // ==================================================
    // SESSION CREATION
    // ==================================================

    private Optional<LiveRaceSnapshot> startSession(
            LiveRaceSnapshot snapshot) {

        sessionId =
                "racefacer-" + UUID.randomUUID();

        candidateSnapshot = null;

        return publish(snapshot);
    }

    // ==================================================
    // SNAPSHOT PUBLICATION
    // ==================================================

    private Optional<LiveRaceSnapshot> publish(
            LiveRaceSnapshot snapshot) {

        acceptedSnapshot = new LiveRaceSnapshot(

                snapshot.providerType(),

                sessionId,

                snapshot.sessionName(),

                snapshot.sessionType(),

                snapshot.sessionStatus(),

                snapshot.durationMillis(),

                snapshot.elapsedTimeMillis(),

                snapshot.remainingTimeMillis(),

                snapshot.remainingLaps(),

                snapshot.receivedAt(),

                snapshot.entries()
        );

        return Optional.of(acceptedSnapshot);
    }

    // ==================================================
    // GETTERS
    // ==================================================

    public synchronized String getSessionId() {

        return sessionId;
    }

    public synchronized boolean hasPendingCandidate() {

        return candidateSnapshot != null;
    }

    public synchronized Optional<LiveRaceSnapshot>
    getAcceptedSnapshot() {

        return Optional.ofNullable(acceptedSnapshot);
    }

    // ==================================================
    // MANUAL RESET
    // ==================================================

    public synchronized void reset() {

        acceptedSnapshot = null;

        candidateSnapshot = null;

        lastObservedTimestamp = null;

        sessionId = null;
    }
}