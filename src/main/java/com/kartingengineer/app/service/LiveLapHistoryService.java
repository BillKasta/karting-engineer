package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LiveLap;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveTimingEntry;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class LiveLapHistoryService {

    private final List<LiveLap> completedLaps =
            new ArrayList<>();

    private final Map<String, Integer> highestLapNumbers =
            new HashMap<>();

    private final Map<String, Integer> recordedLapNumbers =
            new HashMap<>();

    private final Map<String, Integer> observedLapNumbers =
            new HashMap<>();

    private final Map<String, Instant> observedLapStarts =
            new HashMap<>();

    private String observedSessionName;

    private long connectionGeneration = -1;

    private TimingProviderType providerType;

    private String sessionId;

    private Instant lastReceivedAt;

    public synchronized void acceptSnapshot(
            long generation,
            LiveRaceSnapshot snapshot) {

        if (snapshot == null) {

            return;
        }

        if (generation < connectionGeneration) {

            return;
        }

        boolean newConnection =
                generation != connectionGeneration;

        boolean newProvider =
                providerType != snapshot.providerType();

        boolean newSession =
                sessionId != null
                        && snapshot.sessionId() != null
                        && !Objects.equals(
                        sessionId,
                        snapshot.sessionId()
                );

        if (newConnection || newProvider) {

            reset(generation);

        } else {

            if (lastReceivedAt != null
                    && snapshot.receivedAt()
                    .isBefore(lastReceivedAt)) {

                return;
            }

            if (newSession) {

                reset(generation);
            }
        }

        providerType =
                snapshot.providerType();

        if (snapshot.sessionId() != null) {

            sessionId = snapshot.sessionId();
        }

        lastReceivedAt =
                snapshot.receivedAt();

        if (!Objects.equals(
                observedSessionName,
                snapshot.sessionName()
        )) {
            observedLapNumbers.clear();
            observedLapStarts.clear();
        }

        observedSessionName = snapshot.sessionName();

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            trackLapStart(snapshot, entry);

            processEntry(
                    snapshot,
                    entry
            );
        }
    }

    private void trackLapStart(
            LiveRaceSnapshot snapshot,
            LiveTimingEntry entry) {

        String participantId = entry.participantId();
        Integer current = entry.totalLaps();

        if (participantId == null
                || current == null
                || current < 0
                || snapshot.receivedAt() == null) {
            return;
        }

        Integer previous = observedLapNumbers.put(
                participantId,
                current
        );

        if (previous == null || current < previous) {

            observedLapStarts.remove(participantId);

            return;
        }

        if (current > previous) {

            observedLapStarts.put(
                    participantId,
                    snapshot.receivedAt()
            );
        }
    }

    public synchronized Instant getObservedLapStart(
            long generation,
            LiveRaceSnapshot snapshot,
            String participantId,
            Integer lapNumber) {

        if (snapshot == null
                || participantId == null
                || lapNumber == null
                || generation != connectionGeneration
                || providerType != snapshot.providerType()
                || !Objects.equals(
                        sessionId,
                        snapshot.sessionId()
                )
                || !Objects.equals(
                        observedSessionName,
                        snapshot.sessionName()
                )
                || !Objects.equals(
                        lastReceivedAt,
                        snapshot.receivedAt()
                )
                || !Objects.equals(
                        observedLapNumbers.get(participantId),
                        lapNumber
                )) {

            return null;
        }

        return observedLapStarts.get(participantId);
    }

    private void processEntry(
            LiveRaceSnapshot snapshot,
            LiveTimingEntry entry) {

        Integer totalLaps =
                entry.totalLaps();

        Long lastLapMillis =
                entry.lastLapMillis();

        String participantId =
                entry.participantId();

        if (totalLaps == null
                || totalLaps <= 0) {

            return;
        }

        Integer highestLap =
                highestLapNumbers.get(
                        participantId
                );

        if (highestLap != null
                && totalLaps < highestLap) {

            return;
        }

        highestLapNumbers.put(
                participantId,
                totalLaps
        );

        if (lastLapMillis == null
                || lastLapMillis <= 0) {

            return;
        }

        Integer recordedLap =
                recordedLapNumbers.get(
                        participantId
                );

        if (recordedLap != null
                && totalLaps <= recordedLap) {

            return;
        }

        LiveLap lap = new LiveLap(

                connectionGeneration,

                snapshot.providerType(),

                sessionId,

                participantId,

                entry.kartNumber(),

                totalLaps,

                lastLapMillis,

                snapshot.elapsedTimeMillis(),

                snapshot.receivedAt(),

                entry.lastLapTimestamp()
        );

        completedLaps.add(lap);

        recordedLapNumbers.put(
                participantId,
                totalLaps
        );
    }

    public synchronized List<LiveLap> getAllLaps() {

        return List.copyOf(completedLaps);
    }

    public synchronized List<LiveLap> getParticipantLaps(
            String participantId) {

        if (participantId == null
                || participantId.isBlank()) {

            return List.of();
        }

        return completedLaps.stream()

                .filter(lap ->
                        lap.participantId()
                                .equals(participantId)
                )

                .toList();
    }

    public synchronized List<LiveLap> getKartLaps(
            int kartNumber) {

        return completedLaps.stream()

                .filter(lap ->
                        lap.kartNumber() != null
                                && lap.kartNumber() == kartNumber
                )

                .toList();
    }

    public synchronized int getRecordedLapCount() {

        return completedLaps.size();
    }

    public synchronized long getConnectionGeneration() {

        return connectionGeneration;
    }

    public synchronized void clear(long generation) {

        if (generation < connectionGeneration) {

            return;
        }

        reset(generation);
    }

    private void reset(long generation) {

        completedLaps.clear();

        highestLapNumbers.clear();

        recordedLapNumbers.clear();

        observedLapNumbers.clear();

        observedLapStarts.clear();

        observedSessionName = null;

        connectionGeneration = generation;

        providerType = null;

        sessionId = null;

        lastReceivedAt = null;
    }
}