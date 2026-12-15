package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveSessionStatus;
import com.kartingengineer.app.provider.common.LiveTimingEntry;

import java.util.Objects;

public final class LivePitRecoveryPolicy {

    private LivePitRecoveryPolicy() {
    }

    public static boolean canRecover(
            LivePitStop stop,
            LiveRaceSnapshot snapshot) {

        if (stop == null
                || snapshot == null
                || stop.isCompleted()) {

            return false;
        }

        if (snapshot.receivedAt() == null
                || stop.entryTimestamp() == null
                || !snapshot.receivedAt()
                .isAfter(stop.entryTimestamp())) {

            return false;
        }

        if (stop.sessionId() == null
                || !Objects.equals(
                stop.sessionId(),
                snapshot.sessionId()
        )) {

            return false;
        }

        if (snapshot.sessionStatus() == LiveSessionStatus.WAITING
                || snapshot.sessionStatus() == LiveSessionStatus.PAUSED
                || snapshot.sessionStatus() == LiveSessionStatus.FINISHED) {

            return false;
        }

        if (stop.lapNumberAtEntry() == null
                || stop.lapNumberAtEntry() < 0
                || stop.participantId() == null) {

            return false;
        }

        LiveTimingEntry participant = null;

        for (LiveTimingEntry entry : snapshot.entries()) {

            if (Objects.equals(
                    entry.participantId(),
                    stop.participantId()
            )) {

                if (participant != null) {

                    return false;
                }

                participant = entry;
            }
        }

        if (participant == null) {

            return false;
        }

        if (participant.totalLaps() == null) {

            return false;
        }

        long expectedLap =
                (long) stop.lapNumberAtEntry() + 1L;

        if (participant.totalLaps() <= expectedLap) {

            return false;
        }

        if (!Objects.equals(
                participant.kartNumber(),
                stop.outgoingKartNumber()
        )) {

            return false;
        }

        if (Boolean.TRUE.equals(participant.inPit())) {

            return false;
        }

        if (participant.lastLapMillis() == null
                || participant.lastLapMillis() <= 0) {

            return false;
        }

        if (participant.lastLapTimestamp() != null
                && participant.lastLapTimestamp()
                .isBefore(stop.entryTimestamp())) {

            return false;
        }

        long kartAssignments = snapshot.entries()
                .stream()
                .filter(entry ->
                        Objects.equals(
                                entry.kartNumber(),
                                stop.outgoingKartNumber()
                        )
                )
                .count();

        return kartAssignments == 1;
    }
}