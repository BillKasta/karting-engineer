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

        /*
         * RaceFacer does not currently provide
         * a confirmed session ID.
         *
         * Connection and configuration context
         * are checked by LivePitService.
         */

        if (!Objects.equals(
                stop.sessionId(),
                snapshot.sessionId())) {

            return false;
        }

        if (snapshot.sessionStatus() == LiveSessionStatus.WAITING
                || snapshot.sessionStatus() == LiveSessionStatus.PAUSED) {

            return false;
        }

        if (stop.lapNumberAtEntry() == null

                || stop.lapNumberAtEntry() < 0

                || stop.participantId() == null) {

            return false;
        }

        LiveTimingEntry participant = null;

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            if (Objects.equals(
                    entry.participantId(),
                    stop.participantId())) {

                if (participant != null) {

                    return false;
                }

                participant = entry;
            }
        }

        if (participant == null
                || participant.totalLaps() == null) {

            return false;
        }

        long expectedLap =
                (long) stop.lapNumberAtEntry() + 1L;

        if (participant.totalLaps() < expectedLap) {

            return false;
        }

        if (participant.lastLapTimestamp() != null

                && participant.lastLapTimestamp()
                .isBefore(stop.entryTimestamp())) {

            return false;
        }

        /*
         * Case 1:
         * More than one lap has been completed.
         * The original pit lap time is unknown.
         */

        if (participant.totalLaps() > expectedLap) {

            return true;
        }

        /*
         * Case 2:
         * The next lap has been recorded,
         * but its time is missing or invalid.
         */

        return participant.lastLapMillis() == null
                || participant.lastLapMillis() <= 0;
    }
}