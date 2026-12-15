package com.kartingengineer.app.model;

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
        Long pitLapTimeMillis

) {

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

        validateCompletion(completionTimestamp);

        if (pitLapTimeMillis <= 0) {

            throw new IllegalArgumentException(
                    "Pit lap time must be positive"
            );
        }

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
                pitLapTimeMillis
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
                null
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