package com.kartingengineer.app.provider.common;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record LiveRaceSnapshot(

        TimingProviderType providerType,

        String sessionId,

        String sessionName,

        LiveSessionType sessionType,

        LiveSessionStatus sessionStatus,

        Long durationMillis,

        Long elapsedTimeMillis,

        Long remainingTimeMillis,

        Integer remainingLaps,

        Instant receivedAt,

        List<LiveTimingEntry> entries

) {

    public LiveRaceSnapshot {

        Objects.requireNonNull(
                providerType,
                "Provider type is required"
        );

        Objects.requireNonNull(
                receivedAt,
                "Received timestamp is required"
        );

        if (sessionType == null) {

            sessionType = LiveSessionType.UNKNOWN;
        }

        if (sessionStatus == null) {

            sessionStatus = LiveSessionStatus.UNKNOWN;
        }

        if (durationMillis != null
                && durationMillis < 0) {

            throw new IllegalArgumentException(
                    "Duration cannot be negative"
            );
        }

        if (elapsedTimeMillis != null
                && elapsedTimeMillis < 0) {

            throw new IllegalArgumentException(
                    "Elapsed time cannot be negative"
            );
        }

        if (remainingTimeMillis != null
                && remainingTimeMillis < 0) {

            throw new IllegalArgumentException(
                    "Remaining time cannot be negative"
            );
        }

        if (remainingLaps != null
                && remainingLaps < 0) {

            throw new IllegalArgumentException(
                    "Remaining laps cannot be negative"
            );
        }

        entries = entries == null

                ? List.of()

                : List.copyOf(entries);

        Set<String> participantIds =
                new HashSet<>();

        for (LiveTimingEntry entry : entries) {

            if (!participantIds.add(
                    entry.participantId())) {

                throw new IllegalArgumentException(
                        "Duplicate participant ID: "
                                + entry.participantId()
                );
            }
        }
    }

    public int participantCount() {

        return entries.size();
    }

    public boolean hasParticipants() {

        return !entries.isEmpty();
    }
}