package com.kartingengineer.app.model;

import java.time.Duration;
import java.time.Instant;

public record LivePitStop(

        long pitStopId,
        long connectionGeneration,
        String sessionId,
        String participantId,
        String teamName,
        int laneNumber,
        int incomingKartNumber,
        int outgoingKartNumber,
        Integer lapNumberAtEntry,
        Instant entryTimestamp,
        Instant lastLapTimestamp,
        Instant completionTimestamp,
        Long pitLapTimeMillis,
        Long internalElapsedMillis,
        Instant completionDetectedAt,
        Instant observedLapStart

) {

    public LivePitStop(
            long pitStopId,
            long connectionGeneration,
            String sessionId,
            String participantId,
            String teamName,
            int laneNumber,
            int incomingKartNumber,
            int outgoingKartNumber,
            Integer lapNumberAtEntry,
            Instant entryTimestamp,
            Instant lastLapTimestamp,
            Instant completionTimestamp,
            Long pitLapTimeMillis) {

        this(
                pitStopId,
                connectionGeneration,
                sessionId,
                participantId,
                teamName,
                laneNumber,
                incomingKartNumber,
                outgoingKartNumber,
                lapNumberAtEntry,
                entryTimestamp,
                lastLapTimestamp,
                completionTimestamp,
                pitLapTimeMillis,
                null,
                null,
                null
        );
    }

    public LivePitStop(
            long pitStopId,
            long connectionGeneration,
            String sessionId,
            String participantId,
            String teamName,
            int laneNumber,
            int incomingKartNumber,
            int outgoingKartNumber,
            Integer lapNumberAtEntry,
            Instant entryTimestamp,
            Instant lastLapTimestamp,
            Instant completionTimestamp,
            Long pitLapTimeMillis,
            Long internalElapsedMillis,
            Instant completionDetectedAt) {

        this(
                pitStopId,
                connectionGeneration,
                sessionId,
                participantId,
                teamName,
                laneNumber,
                incomingKartNumber,
                outgoingKartNumber,
                lapNumberAtEntry,
                entryTimestamp,
                lastLapTimestamp,
                completionTimestamp,
                pitLapTimeMillis,
                internalElapsedMillis,
                completionDetectedAt,
                null
        );
    }

    public boolean isInternalTimerEstimated() {

        return lastLapTimestamp == null
                || lastLapTimestamp.isAfter(entryTimestamp);
    }

    public Instant internalTimerStart() {

        if (!isInternalTimerEstimated()) {
            return lastLapTimestamp;
        }

        if (observedLapStart != null
                && !observedLapStart.isAfter(entryTimestamp)) {

            return observedLapStart;
        }

        return entryTimestamp;
    }

    public boolean isCompleted() {

        return completionTimestamp != null;
    }

    public boolean isRecovered() {

        return isCompleted()
                && pitLapTimeMillis == null;
    }

    public LivePitStop complete(
            Instant completionTimestamp,
            long pitLapTimeMillis) {

        return complete(
                completionTimestamp,
                pitLapTimeMillis,
                Instant.now()
        );
    }

    public LivePitStop complete(
            Instant completionTimestamp,
            long pitLapTimeMillis,
            Instant detectedAt) {

        validateCompletion(completionTimestamp);

        if (pitLapTimeMillis <= 0) {

            throw new IllegalArgumentException(
                    "Pit lap time must be positive"
            );
        }

        Instant timerStart = internalTimerStart();

        Long internalTime = detectedAt == null
                || detectedAt.isBefore(entryTimestamp)

                ? null

                : Duration.between(
                        timerStart,
                        detectedAt
                ).toMillis();

        return new LivePitStop(

                pitStopId,
                connectionGeneration,
                sessionId,
                participantId,
                teamName,
                laneNumber,
                incomingKartNumber,
                outgoingKartNumber,
                lapNumberAtEntry,
                entryTimestamp,
                lastLapTimestamp,
                completionTimestamp,
                pitLapTimeMillis,
                internalTime,
                detectedAt,
                observedLapStart
        );
    }

    public LivePitStop recover(
            Instant recoveredAt) {

        validateCompletion(recoveredAt);

        return new LivePitStop(

                pitStopId,
                connectionGeneration,
                sessionId,
                participantId,
                teamName,
                laneNumber,
                incomingKartNumber,
                outgoingKartNumber,
                lapNumberAtEntry,
                entryTimestamp,
                lastLapTimestamp,
                recoveredAt,
                null,
                null,
                Instant.now(),
                observedLapStart
        );
    }

    private void validateCompletion(
            Instant timestamp) {

        if (isCompleted()) {

            throw new IllegalStateException(
                    "Pit stop is already completed"
            );
        }

        if (timestamp == null
                || timestamp.isBefore(entryTimestamp)) {

            throw new IllegalArgumentException(
                    "Invalid pit stop completion timestamp"
            );
        }
    }
}