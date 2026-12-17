package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.TimingProviderDetector;
import com.kartingengineer.app.provider.common.*;
import com.kartingengineer.app.provider.racefacer.RaceFacerSessionTracker;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RaceFacerRaceStateIntegrationTest {

    private LiveConnectionService connectionService;

    private LiveLapHistoryService lapHistoryService;

    private LiveParticipantService participantService;

    private LiveRaceConfigurationService configurationService;

    private LiveMyTeamService myTeamService;

    private LivePitService pitService;

    private LiveStintMonitoringService stintService;

    private LivePitTimerService pitTimerService;

    private LivePitStopCounterService counterService;

    private LiveKartStatisticsService kartStatisticsService;

    private RaceFacerSessionTracker tracker;

    private LiveTimingListener listener;

    private LiveRaceConfiguration configuration;

    private long generation;

    private String originalSessionId;

    private Instant lastSnapshotTime;

    private static final String TEST_URL =
            "https://live.racefacer.com/sofiakarting";

    private static final String RACE_NAME =
            "Endurance Race";

    private static final String PARTICIPANT_ID =
            "team-1";

    // ==================================================
    // INITIALIZATION
    // ==================================================

    @BeforeEach
    void setUp() {

        LiveTimingProvider provider =
                mock(LiveTimingProvider.class);

        TimingProviderDetector detector =
                mock(TimingProviderDetector.class);

        DetectedTimingProvider detected =
                mock(DetectedTimingProvider.class);

        when(provider.getProviderType())
                .thenReturn(TimingProviderType.RACEFACER);

        when(detected.providerType())
                .thenReturn(TimingProviderType.RACEFACER);

        when(detector.detect(TEST_URL))
                .thenReturn(detected);

        lapHistoryService =
                new LiveLapHistoryService();

        connectionService =
                new LiveConnectionService(
                        detector,
                        List.of(provider),
                        lapHistoryService
                );

        participantService =
                new LiveParticipantService(
                        connectionService
                );

        configurationService =
                new LiveRaceConfigurationService(
                        participantService
                );

        myTeamService =
                new LiveMyTeamService(
                        participantService
                );

        pitService =
                new LivePitService(
                        configurationService,
                        connectionService
                );

        stintService =
                new LiveStintMonitoringService(
                        myTeamService,
                        pitService,
                        configurationService,
                        connectionService
                );

        pitTimerService =
                new LivePitTimerService(
                        myTeamService,
                        pitService,
                        configurationService
                );

        counterService =
                new LivePitStopCounterService(
                        myTeamService,
                        pitService,
                        configurationService
                );

        kartStatisticsService =
                new LiveKartStatisticsService(
                        lapHistoryService,
                        pitService
                );

        tracker =
                new RaceFacerSessionTracker();

        connectionService.connect(TEST_URL);

        ArgumentCaptor<LiveTimingListener> captor =
                ArgumentCaptor.forClass(
                        LiveTimingListener.class
                );

        verify(provider).connect(
                eq(detected),
                captor.capture()
        );

        listener = captor.getValue();

        generation = connectionService
                .getConnectionState()
                .connectionGeneration();

        lastSnapshotTime =
                Instant.now().minusSeconds(1);

        assertTrue(
                publish(
                        createSnapshot(
                                RACE_NAME,
                                600000L,
                                15, 14, 14
                        )
                )
        );

        originalSessionId = tracker.getSessionId();

        configuration = new LiveRaceConfiguration(
                1,
                10,
                30,
                120,
                3,
                List.of(
                        List.of(20, 21)
                )
        );

        configurationService.configure(
                new LiveRaceConfigurationRequest(
                        generation,
                        originalSessionId,
                        RACE_NAME,
                        configuration
                )
        );

        myTeamService.selectTeam(
                new LiveMyTeamSelectionRequest(
                        PARTICIPANT_ID,
                        generation,
                        originalSessionId,
                        RACE_NAME
                )
        );
    }

    // ==================================================
    // TEST DATA
    // ==================================================

    private LiveRaceSnapshot createSnapshot(
            String raceName,
            long remainingMillis,
            int... laps) {

        List<LiveTimingEntry> entries =
                new ArrayList<>();

        for (int i = 0; i < laps.length; i++) {

            entries.add(
                    new LiveTimingEntry(
                            "team-" + (i + 1),
                            "Team " + (i + 1),
                            null,
                            i + 1,
                            10 + i,
                            laps[i],
                            53000L,
                            52500L,
                            null,
                            null,
                            false,
                            null
                    )
            );
        }

        lastSnapshotTime =
                lastSnapshotTime.plusMillis(1);

        return new LiveRaceSnapshot(
                TimingProviderType.RACEFACER,
                null,
                raceName,
                LiveSessionType.ENDURANCE,
                LiveSessionStatus.RUNNING,
                null,
                null,
                remainingMillis,
                null,
                lastSnapshotTime,
                entries
        );
    }

    // ==================================================
    // SNAPSHOT PUBLICATION
    // ==================================================

    private boolean publish(LiveRaceSnapshot rawSnapshot) {

        String previousSessionId =
                tracker.getSessionId();

        Optional<LiveRaceSnapshot> tracked =
                tracker.accept(rawSnapshot);

        if (tracked.isEmpty()) {

            listener.onConnectionStatusChanged(
                    ConnectionStatus.STALE,
                    "Session identity uncertain"
            );

            return false;
        }

        LiveRaceSnapshot accepted =
                tracked.get();

        if (previousSessionId != null
                && !previousSessionId.equals(
                accepted.sessionId()
        )) {

            listener.onConnectionStatusChanged(
                    ConnectionStatus.STALE,
                    "Session changed"
            );
        }

        listener.onSnapshot(accepted);

        listener.onConnectionStatusChanged(
                ConnectionStatus.CONNECTED,
                "Race data available"
        );

        return true;
    }

    private LiveRaceSnapshot latestSnapshot() {

        return connectionService
                .getLatestSnapshot()
                .orElseThrow();
    }

    private void loseConnection() {

        listener.onConnectionStatusChanged(
                ConnectionStatus.RECONNECTING,
                "Connection lost"
        );
    }

    private void publishNormalProgress() {

        assertTrue(
                publish(
                        createSnapshot(
                                RACE_NAME,
                                540000L,
                                16, 15, 15
                        )
                )
        );
    }

    private void publishSuspiciousReset() {

        assertFalse(
                publish(
                        createSnapshot(
                                RACE_NAME,
                                1200000L,
                                0, 0, 0
                        )
                )
        );
    }

    private void confirmNewRace() {

        publishSuspiciousReset();

        assertTrue(
                publish(
                        createSnapshot(
                                RACE_NAME,
                                1190000L,
                                0, 0, 0
                        )
                )
        );
    }

    // ==================================================
    // PIT HELPERS
    // ==================================================

    private LivePitStopRequest createPitRequest() {

        return new LivePitStopRequest(
                generation,
                originalSessionId,
                RACE_NAME,
                PARTICIPANT_ID,
                1,
                10,
                15
        );
    }

    private LivePitStop performPitStop() {

        return pitService.performPitStop(
                createPitRequest()
        );
    }

    private List<Integer> getPitKartNumbers() {

        return pitService.getPitState()
                .pitLanes()
                .get(0)
                .karts()
                .stream()
                .map(LivePitKartDto::kartNumber)
                .toList();
    }

    private LiveStintStatusDto startManualStint() {

        return stintService.setManualStart(
                new LiveStintStartRequest(
                        generation,
                        originalSessionId,
                        RACE_NAME,
                        PARTICIPANT_ID,
                        300L
                )
        );
    }

    private LivePitStop completePitStop() {

        LivePitStop declared = performPitStop();

        LiveRaceSnapshot raw =
                createSnapshot(
                        RACE_NAME,
                        540000L,
                        16, 15, 15
                );

        Instant completionTime =
                declared.entryTimestamp().plusNanos(1);

        while (Instant.now().isBefore(completionTime)) {
            Thread.onSpinWait();
        }

        lastSnapshotTime = completionTime;

        LiveRaceSnapshot completedSnapshot =
                new LiveRaceSnapshot(
                        raw.providerType(),
                        raw.sessionId(),
                        raw.sessionName(),
                        raw.sessionType(),
                        raw.sessionStatus(),
                        raw.durationMillis(),
                        raw.elapsedTimeMillis(),
                        raw.remainingTimeMillis(),
                        raw.remainingLaps(),
                        completionTime,
                        raw.entries()
                );

        assertTrue(publish(completedSnapshot));

        pitService.updatePitStops();

        LivePitStop completed =
                pitService.getLastCompletedPitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(completed);

        assertTrue(completed.isCompleted());

        return completed;
    }

    private void configureNewRace() {

        configurationService.configure(
                new LiveRaceConfigurationRequest(
                        generation,
                        tracker.getSessionId(),
                        RACE_NAME,
                        new LiveRaceConfiguration(
                                1,
                                10,
                                30,
                                120,
                                3,
                                List.of(
                                        List.of(20, 21)
                                )
                        )
                )
        );
    }

    // ==================================================
    // SAME SESSION
    // ==================================================

    @Test
    void shouldPreserveConfigurationDuringNormalProgress() {

        publishNormalProgress();

        LiveRaceConfigurationDto result =
                configurationService.getConfiguration();

        assertTrue(result.configured());

        assertSame(
                configuration,
                result.configuration()
        );

        assertEquals(
                originalSessionId,
                result.sessionId()
        );
    }

    @Test
    void shouldPreserveSelectedTeamDuringNormalProgress() {

        publishNormalProgress();

        LiveMyTeamDto team =
                myTeamService.getMyTeam();

        assertTrue(team.selected());

        assertTrue(team.available());

        assertEquals(
                PARTICIPANT_ID,
                team.participantId()
        );

        assertEquals(
                16,
                team.totalLaps()
        );
    }

    @Test
    void shouldPreserveSessionAfterReconnection() {

        loseConnection();

        assertTrue(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertFalse(
                myTeamService
                        .getMyTeam()
                        .available()
        );

        publishNormalProgress();

        assertEquals(
                originalSessionId,
                tracker.getSessionId()
        );

        assertEquals(
                generation,
                connectionService
                        .getConnectionState()
                        .connectionGeneration()
        );

        assertTrue(
                myTeamService.getMyTeam().available()
        );
    }

    @Test
    void shouldPreserveModifiedPitLaneAfterReconnection() {

        performPitStop();

        loseConnection();

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );

        publishNormalProgress();

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );
    }

    // ==================================================
    // UNCERTAIN SESSION
    // ==================================================

    @Test
    void shouldKeepLastAcceptedSnapshotWhenSessionIsUncertain() {

        LiveRaceSnapshot before = latestSnapshot();

        publishSuspiciousReset();

        assertEquals(
                ConnectionStatus.STALE,
                connectionService
                        .getConnectionInfo()
                        .status()
        );

        assertSame(
                before,
                latestSnapshot()
        );
    }

    @Test
    void shouldPreserveRaceConfigurationWhileStale() {

        publishSuspiciousReset();

        assertTrue(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertSame(
                configuration,
                configurationService
                        .getConfiguration()
                        .configuration()
        );
    }

    @Test
    void shouldPreserveSelectedTeamWhileStale() {

        publishSuspiciousReset();

        LiveMyTeamDto team =
                myTeamService.getMyTeam();

        assertTrue(team.selected());

        assertFalse(team.available());

        assertEquals(
                PARTICIPANT_ID,
                team.participantId()
        );
    }

    @Test
    void shouldPreserveActivePitWhileStale() {

        LivePitStop original =
                performPitStop();

        publishSuspiciousReset();

        LivePitStop active =
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(active);

        assertEquals(
                original.pitStopId(),
                active.pitStopId()
        );

        assertFalse(
                pitService.getPitState().dataAvailable()
        );

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );
    }

    @Test
    void shouldRejectPitCommandWhileStale() {

        publishSuspiciousReset();

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        this::performPitStop
                );

        assertEquals(
                409,
                exception.getStatusCode().value()
        );

        assertTrue(
                pitService.getPitStopHistory().isEmpty()
        );

        assertEquals(
                List.of(20, 21),
                getPitKartNumbers()
        );
    }

    @Test
    void shouldRestoreOriginalRaceAfterIncorrectSnapshot() {

        startManualStint();

        publishSuspiciousReset();

        assertFalse(
                stintService
                        .getMyTeamStint()
                        .dataAvailable()
        );

        publishNormalProgress();

        assertEquals(
                originalSessionId,
                tracker.getSessionId()
        );

        assertTrue(
                configurationService.isConfigured()
        );

        assertTrue(
                myTeamService.getMyTeam().available()
        );

        assertTrue(
                stintService
                        .getMyTeamStint()
                        .dataAvailable()
        );
    }

    // ==================================================
    // CONFIRMED NEW SESSION
    // ==================================================

    @Test
    void shouldCreateNewSessionIdForConfirmedRace() {

        confirmNewRace();

        assertNotEquals(
                originalSessionId,
                tracker.getSessionId()
        );

        assertEquals(
                tracker.getSessionId(),
                latestSnapshot().sessionId()
        );

        assertEquals(
                generation,
                connectionService
                        .getConnectionState()
                        .connectionGeneration()
        );
    }

    @Test
    void shouldClearConfigurationAndTeamForNewRace() {

        confirmNewRace();

        assertFalse(
                configurationService.isConfigured()
        );

        assertFalse(
                myTeamService.getMyTeam().selected()
        );
    }

    @Test
    void shouldClearPitLanesAndHistoryForNewRace() {

        performPitStop();

        confirmNewRace();

        assertFalse(
                pitService.getPitState().configured()
        );

        assertTrue(
                pitService.getPitState().pitLanes().isEmpty()
        );

        assertTrue(
                pitService.getPitStopHistory().isEmpty()
        );

        assertNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );
    }

    @Test
    void shouldClearPreviousStintForNewRace() {

        startManualStint();

        confirmNewRace();

        assertFalse(
                stintService.getMyTeamStint().visible()
        );
    }

    @Test
    void shouldClearPreviousLapHistoryForNewRace() {

        publishNormalProgress();

        assertFalse(
                lapHistoryService.getAllLaps().isEmpty()
        );

        confirmNewRace();

        assertTrue(
                lapHistoryService.getAllLaps().isEmpty()
        );
    }

    @Test
    void shouldRejectOldPitRequestAfterNewRace() {

        LivePitStopRequest oldRequest =
                createPitRequest();

        confirmNewRace();

        configureNewRace();

        assertThrows(
                ResponseStatusException.class,
                () -> pitService.performPitStop(
                        oldRequest
                )
        );

        assertTrue(
                pitService.getPitStopHistory().isEmpty()
        );
    }

    // ==================================================
    // ADDITIONAL PIT TIMER TESTS
    // ==================================================

    @Test
    void shouldPreserveActivePitDuringConnectionLoss() {

        LivePitStop declared =
                performPitStop();

        loseConnection();

        LivePitStop active =
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(active);

        assertEquals(
                declared.pitStopId(),
                active.pitStopId()
        );

        assertEquals(
                declared.entryTimestamp(),
                active.entryTimestamp()
        );

        assertFalse(active.isCompleted());
    }

    @Test
    void shouldKeepPitTimerVisibleWhileConnectionIsLost() {

        performPitStop();

        assertTrue(
                pitTimerService.getPitTimer().visible()
        );

        loseConnection();

        LivePitTimerDto timer =
                pitTimerService.getPitTimer();

        assertTrue(timer.visible());

        assertFalse(timer.dataAvailable());

        assertEquals(
                LivePitTimerDto.Status.DATA_UNAVAILABLE,
                timer.status()
        );
    }

    @Test
    void shouldClearActivePitTimerForNewRace() {

        performPitStop();

        assertTrue(
                pitTimerService.getPitTimer().visible()
        );

        confirmNewRace();

        LivePitTimerDto timer =
                pitTimerService.getPitTimer();

        assertFalse(timer.visible());

        assertNull(timer.elapsedMillis());

        assertNull(timer.internalElapsedMillis());
    }

    @Test
    void shouldClearCompletedPitTimerForNewRace() {

        LivePitStop completed =
                completePitStop();

        assertNotNull(
                completed.internalElapsedMillis()
        );

        LivePitTimerDto before =
                pitTimerService.getPitTimer();

        assertTrue(before.visible());

        assertTrue(before.completed());

        assertEquals(
                completed.internalElapsedMillis(),
                before.internalElapsedMillis()
        );

        confirmNewRace();

        LivePitTimerDto after =
                pitTimerService.getPitTimer();

        assertFalse(after.visible());

        assertNull(after.elapsedMillis());

        assertNull(after.internalElapsedMillis());

        assertTrue(
                pitService.getPitStopHistory().isEmpty()
        );
    }

    // ==================================================
    // LAP START TRACKING
    // ==================================================

    @Test
    void shouldPreserveObservedLapStartWhileStale() {

        publishNormalProgress();

        LiveRaceSnapshot before =
                latestSnapshot();

        Instant observedStart =
                lapHistoryService.getObservedLapStart(
                        generation,
                        before,
                        PARTICIPANT_ID,
                        16
                );

        assertNotNull(observedStart);

        publishSuspiciousReset();

        assertEquals(
                observedStart,
                lapHistoryService.getObservedLapStart(
                        generation,
                        latestSnapshot(),
                        PARTICIPANT_ID,
                        16
                )
        );
    }

    @Test
    void shouldClearObservedLapStartForNewRace() {

        publishNormalProgress();

        assertNotNull(
                lapHistoryService.getObservedLapStart(
                        generation,
                        latestSnapshot(),
                        PARTICIPANT_ID,
                        16
                )
        );

        confirmNewRace();

        assertNull(
                lapHistoryService.getObservedLapStart(
                        generation,
                        latestSnapshot(),
                        PARTICIPANT_ID,
                        0
                )
        );
    }

    @Test
    void shouldTrackNewLapStartAfterSessionReset() {

        publishNormalProgress();

        confirmNewRace();

        assertTrue(
                publish(
                        createSnapshot(
                                RACE_NAME,
                                1130000L,
                                1, 0, 0
                        )
                )
        );

        LiveRaceSnapshot current =
                latestSnapshot();

        assertEquals(
                current.receivedAt(),
                lapHistoryService.getObservedLapStart(
                        generation,
                        current,
                        PARTICIPANT_ID,
                        1
                )
        );
    }

    // ==================================================
    // MANUAL KART ASSIGNMENTS
    // ==================================================

    @Test
    void shouldClearManualKartAssignmentsForNewRace() {

        LivePitStop original =
                performPitStop();

        assertEquals(
                10,
                original.incomingKartNumber()
        );

        assertEquals(
                20,
                original.outgoingKartNumber()
        );

        confirmNewRace();

        // Allow the services to clear the previous context.

        pitService.getPitState();

        configureNewRace();

        LivePitStop newStop =
                pitService.performPitStop(
                        new LivePitStopRequest(
                                generation,
                                tracker.getSessionId(),
                                RACE_NAME,
                                PARTICIPANT_ID,
                                1,
                                10,
                                0
                        )
                );

        assertEquals(
                10,
                newStop.incomingKartNumber()
        );

        assertEquals(
                20,
                newStop.outgoingKartNumber()
        );

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );
    }

    // ==================================================
    // PIT COUNTER
    // ==================================================

    @Test
    void shouldClearPitCounterForNewRace() {

        completePitStop();

        assertTrue(
                counterService.getPitStopCounter().visible()
        );

        confirmNewRace();

        assertFalse(
                counterService.getPitStopCounter().visible()
        );
    }

    // ==================================================
    // KART STATISTICS
    // ==================================================

    @Test
    void shouldClearKartStatisticsForNewRace() {

        completePitStop();

        confirmNewRace();

        assertTrue(
                kartStatisticsService
                        .getKartStintHistory(10)
                        .isEmpty()
        );

        assertTrue(
                kartStatisticsService
                        .getKartStintHistory(20)
                        .isEmpty()
        );

        assertTrue(
                kartStatisticsService
                        .getPitStateWithStatistics()
                        .pitLanes()
                        .isEmpty()
        );
    }

    // ==================================================
    // LAP HISTORY
    // ==================================================

    @Test
    void shouldPreserveLapHistoryWhileSessionIsUncertain() {

        publishNormalProgress();

        var previousLaps =
                lapHistoryService.getAllLaps();

        assertFalse(previousLaps.isEmpty());

        publishSuspiciousReset();

        assertEquals(
                previousLaps,
                lapHistoryService.getAllLaps()
        );
    }
}