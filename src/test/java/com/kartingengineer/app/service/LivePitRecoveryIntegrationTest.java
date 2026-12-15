package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LivePitRecoveryIntegrationTest {

    private static final long GENERATION = 2L;

    private static final String SESSION_ID =
            "pixelcom-race-1";

    private static final String SESSION_NAME =
            "Endurance Race";

    private static final String PARTICIPANT_ID =
            "team-1";

    private LiveConnectionService connectionService;

    private LiveParticipantService participantService;

    private LiveRaceConfigurationService configurationService;

    private LiveMyTeamService myTeamService;

    private LivePitService pitService;

    private LivePitTimerService pitTimerService;

    private LivePitStopCounterService counterService;

    private LiveStintMonitoringService stintService;

    private LivePitStop declaredStop;

    @BeforeEach
    void setUp() {

        connectionService =
                mock(LiveConnectionService.class);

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

        stintService =
                new LiveStintMonitoringService(
                        myTeamService,
                        pitService,
                        configurationService,
                        connectionService
                );

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                10,
                15,
                53000L,
                false,
                Instant.now().minusMillis(100)
        );

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        1,
                        10,
                        30,
                        120,
                        3,
                        List.of(
                                List.of(20, 21, 22)
                        )
                );

        configurationService.configure(
                new LiveRaceConfigurationRequest(
                        GENERATION,
                        SESSION_ID,
                        SESSION_NAME,
                        configuration
                )
        );

        myTeamService.selectTeam(
                new LiveMyTeamSelectionRequest(
                        PARTICIPANT_ID,
                        GENERATION,
                        SESSION_ID,
                        SESSION_NAME
                )
        );

        declaredStop = pitService.performPitStop(
                new LivePitStopRequest(
                        GENERATION,
                        SESSION_ID,
                        SESSION_NAME,
                        PARTICIPANT_ID,
                        1,
                        10,
                        15
                )
        );
    }

    // ==================================================
    // TEST DATA
    // ==================================================

    private void publishSnapshot(
            ConnectionStatus connectionStatus,
            int kartNumber,
            int totalLaps,
            Long lapTime,
            Boolean inPit,
            Instant receivedAt) {

        LiveTimingEntry participant =
                new LiveTimingEntry(
                        PARTICIPANT_ID,
                        "Team Fire",
                        null,
                        1,
                        kartNumber,
                        totalLaps,
                        lapTime,
                        52000L,
                        LiveTimingGap.unknown(),
                        LiveTimingGap.unknown(),
                        inPit,
                        null
                );

        LiveRaceSnapshot snapshot =
                new LiveRaceSnapshot(
                        TimingProviderType.PIXELCOM,
                        SESSION_ID,
                        SESSION_NAME,
                        LiveSessionType.ENDURANCE,
                        LiveSessionStatus.RUNNING,
                        7200000L,
                        1200000L,
                        6000000L,
                        null,
                        receivedAt,
                        List.of(participant)
                );

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(
                        OperatingMode.LIVE,
                        TimingProviderType.PIXELCOM,
                        connectionStatus,
                        receivedAt,
                        receivedAt,
                        "Test connection"
                );

        when(connectionService.getConnectionState())
                .thenReturn(
                        new LiveConnectionService
                                .LiveConnectionState(
                                GENERATION,
                                info,
                                snapshot
                        )
                );
    }

    private Instant timestampAfter(Instant previous) {

        return assertTimeoutPreemptively(
                Duration.ofSeconds(2),
                () -> {

                    Instant now = Instant.now();

                    while (!now.isAfter(previous)) {

                        Thread.sleep(1);

                        now = Instant.now();
                    }

                    return now;
                }
        );
    }

    private void loseConnection() {

        publishSnapshot(
                ConnectionStatus.RECONNECTING,
                10,
                15,
                53000L,
                null,
                declaredStop.entryTimestamp()
        );

        pitService.updatePitStops();
    }

    private LivePitStop recoverPitStop() {

        loseConnection();

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                20,
                18,
                53000L,
                false,
                timestampAfter(
                        declaredStop.entryTimestamp()
                )
        );

        pitService.updatePitStops();

        LivePitStop recovered =
                pitService.getLastCompletedPitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(recovered);

        assertTrue(recovered.isRecovered());

        return recovered;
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

    private LivePitStop declareSecondPitStop() {

        return pitService.performPitStop(
                new LivePitStopRequest(
                        GENERATION,
                        SESSION_ID,
                        SESSION_NAME,
                        PARTICIPANT_ID,
                        1,
                        20,
                        18
                )
        );
    }

    // ==================================================
    // RECOVERY
    // ==================================================

    @Test
    void shouldRecoverActivePitAfterReconnection() {

        LivePitStop recovered = recoverPitStop();

        assertTrue(recovered.isCompleted());

        assertTrue(recovered.isRecovered());

        assertNull(recovered.pitLapTimeMillis());

        assertEquals(
                declaredStop.pitStopId(),
                recovered.pitStopId()
        );

        assertNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );
    }

    @Test
    void shouldPreservePitQueueAfterRecovery() {

        recoverPitStop();

        assertEquals(
                List.of(21, 22, 10),
                getPitKartNumbers()
        );
    }

    @Test
    void shouldNotDuplicateRecoveredPitStop() {

        recoverPitStop();

        for (int i = 0; i < 10; i++) {

            pitService.updatePitStops();
        }

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );

        assertEquals(
                1,
                pitService.getPitState()
                        .completedPitStops()
        );
    }

    // ==================================================
    // PIT STOP COUNTER
    // ==================================================

    @Test
    void shouldCountRecoveredPitAsUnverified() {

        recoverPitStop();

        LivePitStopCounterDto counter =
                counterService.getPitStopCounter();

        assertTrue(counter.visible());

        assertTrue(counter.dataAvailable());

        assertEquals(
                1,
                counter.completedPitStops()
        );

        assertEquals(
                1,
                counter.unverifiedPitStops()
        );

        assertEquals(
                0,
                counter.validPitStops()
        );

        assertEquals(
                0,
                counter.invalidPitStops()
        );

        assertEquals(
                0,
                counter.activePitStops()
        );
    }

    @Test
    void shouldNotReduceRequiredPitStopsAfterRecovery() {

        recoverPitStop();

        LivePitStopCounterDto counter =
                counterService.getPitStopCounter();

        assertEquals(
                3,
                counter.requiredPitStops()
        );

        assertEquals(
                3,
                counter.remainingPitStops()
        );

        assertFalse(
                counter.requirementCompleted()
        );
    }

    // ==================================================
    // PIT TIMER
    // ==================================================

    @Test
    void shouldNotDisplayInventedPitTimeAfterRecovery() {

        recoverPitStop();

        LivePitTimerDto timer =
                pitTimerService.getPitTimer();

        assertTrue(timer.visible());

        assertTrue(timer.completed());

        assertFalse(timer.dataAvailable());

        assertNull(timer.elapsedMillis());

        assertNull(timer.remainingMillis());

        assertEquals(
                LivePitTimerDto.Status.DATA_UNAVAILABLE,
                timer.status()
        );
    }

    // ==================================================
    // STINT MONITOR
    // ==================================================

    @Test
    void shouldStartNextStintWithUnknownTime() {

        recoverPitStop();

        LiveStintStatusDto stint =
                stintService.getMyTeamStint();

        assertTrue(stint.visible());

        assertTrue(stint.dataAvailable());

        assertEquals(
                2,
                stint.stintNumber()
        );

        assertNull(stint.elapsedMillis());

        assertNull(stint.minimumReached());

        assertNull(stint.maximumReached());

        assertEquals(
                LiveStintStatusDto.Status.UNKNOWN_START,
                stint.status()
        );
    }

    @Test
    void shouldAllowManualStintStartAfterRecovery() {

        recoverPitStop();

        LiveStintStatusDto stint =
                stintService.setManualStart(
                        new LiveStintStartRequest(
                                GENERATION,
                                SESSION_ID,
                                SESSION_NAME,
                                PARTICIPANT_ID,
                                300L
                        )
                );

        assertTrue(stint.visible());

        assertTrue(stint.dataAvailable());

        assertNotNull(stint.elapsedMillis());

        assertTrue(
                stint.elapsedMillis() >= 300000L
        );

        assertEquals(
                2,
                stint.stintNumber()
        );

        assertEquals(
                LiveStintStatusDto.Status.BELOW_MINIMUM,
                stint.status()
        );
    }

    @Test
    void shouldPreserveManualStintStartAfterRepeatedUpdates() {

        recoverPitStop();

        LiveStintStatusDto first =
                stintService.setManualStart(
                        new LiveStintStartRequest(
                                GENERATION,
                                SESSION_ID,
                                SESSION_NAME,
                                PARTICIPANT_ID,
                                300L
                        )
                );

        pitService.updatePitStops();

        pitService.updatePitStops();

        LiveStintStatusDto second =
                stintService.getMyTeamStint();

        assertEquals(
                first.stintKey(),
                second.stintKey()
        );

        assertNotNull(second.elapsedMillis());

        assertTrue(
                second.elapsedMillis()
                        >= first.elapsedMillis()
        );
    }

    // ==================================================
    // NEXT PIT STOP
    // ==================================================

    @Test
    void shouldAllowSecondPitStopAfterRecovery() {

        recoverPitStop();

        LivePitStop second =
                declareSecondPitStop();

        assertEquals(
                20,
                second.incomingKartNumber()
        );

        assertEquals(
                21,
                second.outgoingKartNumber()
        );

        assertFalse(second.isCompleted());

        assertEquals(
                2,
                pitService.getPitStopHistory().size()
        );

        assertEquals(
                List.of(22, 10, 20),
                getPitKartNumbers()
        );
    }

    @Test
    void shouldCountRecoveredAndValidPitSeparately() {

        recoverPitStop();

        LivePitStop second =
                declareSecondPitStop();

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                21,
                19,
                125000L,
                false,
                timestampAfter(
                        second.entryTimestamp()
                )
        );

        pitService.updatePitStops();

        LivePitStopCounterDto counter =
                counterService.getPitStopCounter();

        assertEquals(
                2,
                counter.completedPitStops()
        );

        assertEquals(
                1,
                counter.unverifiedPitStops()
        );

        assertEquals(
                1,
                counter.validPitStops()
        );

        assertEquals(
                0,
                counter.invalidPitStops()
        );

        assertEquals(
                2,
                counter.remainingPitStops()
        );
    }

    @Test
    void shouldStartKnownStintAfterNextNormalPit() {

        recoverPitStop();

        LivePitStop second =
                declareSecondPitStop();

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                21,
                19,
                125000L,
                false,
                timestampAfter(
                        second.entryTimestamp()
                )
        );

        pitService.updatePitStops();

        LiveStintStatusDto stint =
                stintService.getMyTeamStint();

        assertEquals(
                3,
                stint.stintNumber()
        );

        assertNotNull(stint.elapsedMillis());

        assertEquals(
                LiveStintStatusDto.Status.BELOW_MINIMUM,
                stint.status()
        );
    }

    // ==================================================
    // SAFETY CHECKS
    // ==================================================

    @Test
    void shouldNotRecoverWhileConnectionIsStale() {

        publishSnapshot(
                ConnectionStatus.STALE,
                20,
                18,
                53000L,
                false,
                timestampAfter(
                        declaredStop.entryTimestamp()
                )
        );

        pitService.updatePitStops();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        assertEquals(
                0,
                pitService.getPitState()
                        .completedPitStops()
        );

        assertFalse(
                pitService.getPitState()
                        .dataAvailable()
        );
    }

    @Test
    void shouldNotRecoverWithWrongOutgoingKart() {

        loseConnection();

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                30,
                18,
                53000L,
                false,
                timestampAfter(
                        declaredStop.entryTimestamp()
                )
        );

        pitService.updatePitStops();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        assertEquals(
                0,
                pitService.getPitState()
                        .completedPitStops()
        );
    }

    @Test
    void shouldNotRecoverWhileParticipantIsStillInPit() {

        loseConnection();

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                20,
                18,
                53000L,
                true,
                timestampAfter(
                        declaredStop.entryTimestamp()
                )
        );

        pitService.updatePitStops();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        assertEquals(
                0,
                pitService.getPitState()
                        .completedPitStops()
        );
    }

    @Test
    void shouldNotRecoverUsingExpiredRaceData() {

        publishSnapshot(
                ConnectionStatus.CONNECTED,
                20,
                18,
                53000L,
                false,
                Instant.now().minusSeconds(95)
        );

        pitService.updatePitStops();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        assertFalse(
                pitService.getPitState()
                        .dataAvailable()
        );
    }
}