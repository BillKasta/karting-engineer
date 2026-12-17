package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LivePitAndStintReconnectTest {

    private LiveConnectionService connectionService;

    private LiveParticipantService participantService;

    private LiveRaceConfigurationService configurationService;

    private LiveMyTeamService myTeamService;

    private LivePitService pitService;

    private LiveStintMonitoringService stintService;

    private static final long GENERATION = 2L;

    private static final String SESSION_NAME =
            "Endurance Race";

    private static final String PARTICIPANT_ID =
            "team-1";

    @BeforeEach
    void setUp() {

        connectionService =
                mock(LiveConnectionService.class);

        participantService =
                mock(LiveParticipantService.class);

        configurationService =
                new LiveRaceConfigurationService(
                        participantService
                );

        myTeamService =
                new LiveMyTeamService(
                        participantService
                );

        pitService = new LivePitService(
                configurationService,
                connectionService
        );

        stintService = new LiveStintMonitoringService(
                myTeamService,
                pitService,
                configurationService,
                connectionService
        );

        setState(
                GENERATION,
                ConnectionStatus.CONNECTED,
                10,
                15,
                53000L
        );

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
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
                        GENERATION,
                        null,
                        SESSION_NAME,
                        configuration
                )
        );

        myTeamService.selectTeam(
                new LiveMyTeamSelectionRequest(
                        PARTICIPANT_ID,
                        GENERATION,
                        null,
                        SESSION_NAME
                )
        );
    }

    private void setState(
            long generation,
            ConnectionStatus status,
            int kartNumber,
            int totalLaps,
            long lastLapMillis) {

        Instant now = Instant.now();

        LiveTimingEntry entry =
                new LiveTimingEntry(
                        PARTICIPANT_ID,
                        "Team Fire",
                        null,
                        1,
                        kartNumber,
                        totalLaps,
                        lastLapMillis,
                        52500L,
                        null,
                        null,
                        false,
                        null
                );

        LiveRaceSnapshot snapshot =
                new LiveRaceSnapshot(
                        TimingProviderType.PIXELCOM,
                        null,
                        SESSION_NAME,
                        LiveSessionType.UNKNOWN,
                        LiveSessionStatus.RUNNING,
                        3600000L,
                        900000L,
                        2700000L,
                        null,
                        now,
                        List.of(entry)
                );

        ProviderConnectionInfo connectionInfo =
                new ProviderConnectionInfo(
                        OperatingMode.LIVE,
                        TimingProviderType.PIXELCOM,
                        status,
                        now,
                        now,
                        status.name()
                );

        when(connectionService.getConnectionState())
                .thenReturn(
                        new LiveConnectionService.LiveConnectionState(
                                generation,
                                connectionInfo,
                                snapshot
                        )
                );

        boolean available =
                status == ConnectionStatus.CONNECTED;

        LiveParticipantDto participant =
                new LiveParticipantDto(
                        TimingProviderType.PIXELCOM,
                        PARTICIPANT_ID,
                        "Team Fire",
                        null,
                        1,
                        kartNumber,
                        totalLaps,
                        lastLapMillis,
                        52500L,
                        false
                );

        LiveParticipantSnapshot participantSnapshot =
                new LiveParticipantSnapshot(
                        generation,
                        TimingProviderType.PIXELCOM,
                        status,
                        null,
                        available ? SESSION_NAME : null,
                        available ? now : null,
                        available,
                        available
                                ? List.of(participant)
                                : List.of()
                );

        when(participantService.getParticipantSnapshot())
                .thenReturn(participantSnapshot);
    }

    private LivePitStopRequest createPitRequest() {

        return new LivePitStopRequest(
                GENERATION,
                null,
                SESSION_NAME,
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

    private void loseConnection() {

        setState(
                GENERATION,
                ConnectionStatus.RECONNECTING,
                10,
                15,
                53000L
        );
    }

    private void restoreConnection() {

        setState(
                GENERATION,
                ConnectionStatus.CONNECTED,
                10,
                15,
                53000L
        );
    }

    private void restoreWithCompletedPit() {

        LivePitStop activeStop =
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(activeStop);

        // Ensure that the restored snapshot is newer
        // than the pit entry timestamp.

        assertTimeoutPreemptively(
                Duration.ofSeconds(2),
                () -> {

                    while (!Instant.now().isAfter(
                            activeStop.entryTimestamp()
                    )) {

                        Thread.sleep(1);
                    }
                }
        );

        setState(
                GENERATION,
                ConnectionStatus.CONNECTED,
                20,
                16,
                125000L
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
                        GENERATION,
                        null,
                        SESSION_NAME,
                        PARTICIPANT_ID,
                        300L
                )
        );
    }

    // ==================================================
    // PIT LANE PRESERVATION
    // ==================================================

    @Test
    void shouldPreservePitLaneOrderDuringReconnection() {

        performPitStop();

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );

        loseConnection();

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );

        restoreConnection();

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );
    }

    @Test
    void shouldPreserveActivePitStopDuringReconnection() {

        LivePitStop original = performPitStop();

        loseConnection();

        LivePitStop active =
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(active);

        assertEquals(
                original.pitStopId(),
                active.pitStopId()
        );

        assertFalse(active.isCompleted());

        restoreConnection();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );
    }

    @Test
    void shouldPreservePitHistoryDuringReconnection() {

        LivePitStop original = performPitStop();

        loseConnection();

        List<LivePitStop> history =
                pitService.getPitStopHistory();

        assertEquals(1, history.size());

        assertEquals(
                original.pitStopId(),
                history.get(0).pitStopId()
        );

        restoreConnection();

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );
    }

    @Test
    void shouldMarkPitDataUnavailableDuringReconnection() {

        loseConnection();

        LivePitStateDto state =
                pitService.getPitState();

        assertTrue(state.configured());

        assertFalse(state.dataAvailable());

        assertEquals(
                List.of(20, 21),
                getPitKartNumbers()
        );
    }

    // ==================================================
    // PIT COMMAND PROTECTION
    // ==================================================

    @Test
    void shouldRejectPitStopDuringReconnection() {

        loseConnection();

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
    void shouldRejectDuplicateActivePitAfterReconnection() {

        performPitStop();

        loseConnection();

        restoreConnection();

        assertThrows(
                ResponseStatusException.class,
                this::performPitStop
        );

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );
    }

    // ==================================================
    // PIT COMPLETION
    // ==================================================

    @Test
    void shouldCompleteActivePitWithNewDataAfterReconnection() {

        LivePitStop original = performPitStop();

        loseConnection();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        restoreWithCompletedPit();

        pitService.updatePitStops();

        assertNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        LivePitStop completed =
                pitService.getLastCompletedPitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(completed);

        assertTrue(completed.isCompleted());

        assertEquals(
                original.pitStopId(),
                completed.pitStopId()
        );

        assertEquals(
                125000L,
                completed.pitLapTimeMillis()
        );

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );
    }

    @Test
    void shouldNotCompletePitTwiceAfterReconnection() {

        performPitStop();

        loseConnection();

        restoreWithCompletedPit();

        pitService.updatePitStops();

        pitService.updatePitStops();

        pitService.updatePitStops();

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );

        assertEquals(
                1,
                pitService.getPitState().completedPitStops()
        );

        assertTrue(
                pitService.getPitState()
                        .activePitStops()
                        .isEmpty()
        );
    }

    @Test
    void shouldRecoverPitWithoutGuessingPitTimeWhenLapsAreMissing() {

        LivePitStop original = performPitStop();

        loseConnection();

        assertNotNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        // Ensure that the restored snapshot is newer
        // than the original pit entry timestamp.

        assertTimeoutPreemptively(
                Duration.ofSeconds(2),
                () -> {

                    while (!Instant.now().isAfter(
                            original.entryTimestamp()
                    )) {

                        Thread.sleep(1);
                    }
                }
        );

        // Expected lap is 16, but the first
        // available snapshot reports lap 18.
        //
        // The pit stop must be recovered without
        // inventing the actual pit lap time.

        setState(
                GENERATION,
                ConnectionStatus.CONNECTED,
                20,
                18,
                53000L
        );

        pitService.updatePitStops();

        // The pit stop must no longer be active.

        assertNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        LivePitStop recovered =
                pitService.getLastCompletedPitStop(
                        PARTICIPANT_ID
                );

        assertNotNull(recovered);

        assertTrue(recovered.isCompleted());

        assertTrue(recovered.isRecovered());

        // The actual pit lap time is unknown.
        // Do not use the reported lap 18 time.

        assertNull(
                recovered.pitLapTimeMillis()
        );

        // Preserve the original pit stop identity.

        assertEquals(
                original.pitStopId(),
                recovered.pitStopId()
        );

        assertEquals(
                original.entryTimestamp(),
                recovered.entryTimestamp()
        );

        assertEquals(
                original.incomingKartNumber(),
                recovered.incomingKartNumber()
        );

        assertEquals(
                original.outgoingKartNumber(),
                recovered.outgoingKartNumber()
        );

        assertNotNull(
                recovered.completionTimestamp()
        );

        assertEquals(
                1,
                pitService.getPitState().completedPitStops()
        );

        assertTrue(
                pitService.getPitState()
                        .activePitStops()
                        .isEmpty()
        );

        // Repeated snapshots must not duplicate
        // the recovered pit stop.

        pitService.updatePitStops();

        pitService.updatePitStops();

        assertEquals(
                1,
                pitService.getPitStopHistory().size()
        );

        assertEquals(
                1,
                pitService.getPitState().completedPitStops()
        );

        // The pit lane order must remain unchanged.

        assertEquals(
                List.of(21, 10),
                getPitKartNumbers()
        );
    }

    // ==================================================
    // STINT PRESERVATION
    // ==================================================

    @Test
    void shouldHideStintDataDuringReconnection() {

        startManualStint();

        loseConnection();

        LiveStintStatusDto stint =
                stintService.getMyTeamStint();

        assertTrue(stint.visible());

        assertFalse(stint.dataAvailable());

        assertEquals(
                LiveStintStatusDto.Status.DATA_UNAVAILABLE,
                stint.status()
        );
    }

    @Test
    void shouldPreserveManualStintAfterReconnection() {

        LiveStintStatusDto before =
                startManualStint();

        loseConnection();

        stintService.getMyTeamStint();

        restoreConnection();

        LiveStintStatusDto after =
                stintService.getMyTeamStint();

        assertTrue(after.visible());

        assertTrue(after.dataAvailable());

        assertEquals(
                before.stintKey(),
                after.stintKey()
        );

        assertEquals(
                before.stintNumber(),
                after.stintNumber()
        );

        assertNotNull(after.elapsedMillis());

        assertTrue(
                after.elapsedMillis()
                        >= before.elapsedMillis()
        );

        assertTrue(
                after.elapsedMillis() >= 300000L
        );
    }

    @Test
    void shouldRejectManualStintStartDuringReconnection() {

        loseConnection();

        assertThrows(
                ResponseStatusException.class,
                this::startManualStint
        );
    }

    @Test
    void shouldStartNextStintAfterRecoveredPitCompletion() {

        LiveStintStatusDto firstStint =
                startManualStint();

        performPitStop();

        loseConnection();

        stintService.getMyTeamStint();

        restoreWithCompletedPit();

        pitService.updatePitStops();

        LiveStintStatusDto nextStint =
                stintService.getMyTeamStint();

        assertTrue(nextStint.dataAvailable());

        assertEquals(
                2,
                nextStint.stintNumber()
        );

        assertNotEquals(
                firstStint.stintKey(),
                nextStint.stintKey()
        );

        assertNotNull(
                nextStint.elapsedMillis()
        );

        assertTrue(
                nextStint.elapsedMillis() >= 0L
        );
    }

    // ==================================================
    // NEW CONNECTION
    // ==================================================

    @Test
    void shouldClearPitAndStintStateWhenGenerationChanges() {

        startManualStint();

        performPitStop();

        loseConnection();

        setState(
                GENERATION + 1,
                ConnectionStatus.CONNECTED,
                10,
                15,
                53000L
        );

        assertFalse(
                pitService.getPitState().configured()
        );

        assertTrue(
                pitService.getPitStopHistory().isEmpty()
        );

        assertTrue(
                pitService.getPitState().pitLanes().isEmpty()
        );

        assertNull(
                pitService.getActivePitStop(
                        PARTICIPANT_ID
                )
        );

        assertFalse(
                stintService.getMyTeamStint().visible()
        );
    }
}