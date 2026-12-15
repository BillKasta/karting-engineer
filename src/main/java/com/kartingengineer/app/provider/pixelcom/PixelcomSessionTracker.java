package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.TimingProviderType;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class PixelcomSessionTracker {

    private LiveRaceSnapshot acceptedSnapshot;

    private LiveRaceSnapshot candidateSnapshot;

    private String sessionId;

    public synchronized Optional<LiveRaceSnapshot> accept(
            LiveRaceSnapshot current) {

        if (current == null
                || current.providerType()
                != TimingProviderType.PIXELCOM
                || current.receivedAt() == null
                || current.entries().isEmpty()) {

            candidateSnapshot = null;

            return Optional.empty();
        }

        if (acceptedSnapshot == null) {

            return startSession(current);
        }

        if (!current.receivedAt().isAfter(
                acceptedSnapshot.receivedAt()
        )) {

            return Optional.empty();
        }

        PixelcomSessionDetector.Result result =
                PixelcomSessionDetector.detect(
                        acceptedSnapshot,
                        current
                );

        if (result ==
                PixelcomSessionDetector.Result.SAME_SESSION) {

            candidateSnapshot = null;

            return publish(current);
        }

        if (!hasStrongResetEvidence(
                acceptedSnapshot,
                current
        )) {

            candidateSnapshot = null;

            return Optional.empty();
        }

        if (candidateSnapshot != null
                && isCandidateConfirmed(
                candidateSnapshot,
                current
        )) {

            return startSession(current);
        }

        candidateSnapshot = current;

        return Optional.empty();
    }

    private boolean hasStrongResetEvidence(
            LiveRaceSnapshot previous,
            LiveRaceSnapshot current) {

        // Ignore the actual race names during this
        // comparison. A name change alone is not
        // enough to confirm a new session.

        LiveRaceSnapshot previousComparable =
                copySnapshot(
                        previous,
                        null,
                        "Session comparison"
                );

        LiveRaceSnapshot currentComparable =
                copySnapshot(
                        current,
                        null,
                        "Session comparison"
                );

        return PixelcomSessionDetector.detect(
                previousComparable,
                currentComparable
        ) == PixelcomSessionDetector.Result.NEW_SESSION;
    }

    private boolean isCandidateConfirmed(
            LiveRaceSnapshot candidate,
            LiveRaceSnapshot current) {

        if (!Objects.equals(
                candidate.sessionName(),
                current.sessionName()
        )) {

            return false;
        }

        if (candidate.elapsedTimeMillis() == null
                || current.elapsedTimeMillis() == null
                || current.elapsedTimeMillis()
                <= candidate.elapsedTimeMillis()) {

            return false;
        }

        return PixelcomSessionDetector.detect(
                candidate,
                current
        ) == PixelcomSessionDetector.Result.SAME_SESSION;
    }

    private Optional<LiveRaceSnapshot> startSession(
            LiveRaceSnapshot snapshot) {

        sessionId = "pixelcom-" + UUID.randomUUID();

        candidateSnapshot = null;

        return publish(snapshot);
    }

    private Optional<LiveRaceSnapshot> publish(
            LiveRaceSnapshot snapshot) {

        acceptedSnapshot = copySnapshot(
                snapshot,
                sessionId,
                snapshot.sessionName()
        );

        return Optional.of(acceptedSnapshot);
    }

    private LiveRaceSnapshot copySnapshot(
            LiveRaceSnapshot source,
            String id,
            String name) {

        return new LiveRaceSnapshot(
                source.providerType(),
                id,
                name,
                source.sessionType(),
                source.sessionStatus(),
                source.durationMillis(),
                source.elapsedTimeMillis(),
                source.remainingTimeMillis(),
                source.remainingLaps(),
                source.receivedAt(),
                source.entries()
        );
    }

    public synchronized String getSessionId() {

        return sessionId;
    }

    public synchronized void reset() {

        acceptedSnapshot = null;

        candidateSnapshot = null;

        sessionId = null;
    }
}