package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveRaceStatePreservationTest {

    private LiveParticipantService participantService;

    private LiveRaceConfigurationService configurationService;

    private LiveMyTeamService myTeamService;

    private LiveRaceConfiguration configuration;

    private static final long GENERATION = 2L;

    private static final String SESSION_ID = "race-1";

    private static final String SESSION_NAME = "Endurance Race";

    private static final String PARTICIPANT_ID = "team-1";

    @BeforeEach
    void setUp() {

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

        configuration = new LiveRaceConfiguration(
                2,
                10,
                30,
                120,
                3,
                List.of(
                        List.of(20, 21),
                        List.of(22, 23)
                )
        );

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                SESSION_ID,
                SESSION_NAME,
                true
        );
    }

    private LiveParticipantDto createParticipant(
            TimingProviderType provider,
            int kartNumber,
            int totalLaps) {

        return new LiveParticipantDto(
                provider,
                PARTICIPANT_ID,
                "Team Fire",
                null,
                1,
                kartNumber,
                totalLaps,
                53000L,
                52500L,
                false
        );
    }

    private void setSnapshot(
            long generation,
            TimingProviderType provider,
            ConnectionStatus status,
            String sessionId,
            String sessionName,
            boolean available) {

        LiveParticipantSnapshot snapshot =
                new LiveParticipantSnapshot(
                        generation,
                        provider,
                        status,
                        sessionId,
                        sessionName,
                        available ? Instant.now() : null,
                        available
                                ? true
                                : false,
                        available
                                ? List.of(
                                createParticipant(
                                        provider,
                                        10,
                                        15
                                )
                        )
                                : List.of()
                );

        when(participantService.getParticipantSnapshot())
                .thenReturn(snapshot);
    }

    private void configureRace() {

        configurationService.configure(
                new LiveRaceConfigurationRequest(
                        GENERATION,
                        SESSION_ID,
                        SESSION_NAME,
                        configuration
                )
        );
    }

    private void selectMyTeam() {

        myTeamService.selectTeam(
                new LiveMyTeamSelectionRequest(
                        PARTICIPANT_ID,
                        GENERATION,
                        SESSION_ID,
                        SESSION_NAME
                )
        );
    }

    private void initializeRace() {

        configureRace();

        selectMyTeam();
    }

    private void simulateReconnection() {

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.RECONNECTING,
                null,
                null,
                false
        );
    }

    private void restoreSameRace() {

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                SESSION_ID,
                SESSION_NAME,
                true
        );
    }

    @Test
    void shouldPreserveRaceConfigurationDuringReconnection() {

        configureRace();

        simulateReconnection();

        LiveRaceConfigurationDto result =
                configurationService.getConfiguration();

        assertTrue(result.configured());

        assertSame(
                configuration,
                result.configuration()
        );

        assertEquals(
                GENERATION,
                result.connectionGeneration()
        );
    }

    @Test
    void shouldPreserveInitialPitLanesDuringReconnection() {

        configureRace();

        simulateReconnection();

        LiveRaceConfigurationDto result =
                configurationService.getConfiguration();

        assertEquals(
                List.of(
                        List.of(20, 21),
                        List.of(22, 23)
                ),
                result.configuration().initialPitKarts()
        );
    }

    @Test
    void shouldPreserveRaceRulesDuringReconnection() {

        configureRace();

        simulateReconnection();

        LiveRaceConfiguration rules =
                configurationService
                        .getConfiguration()
                        .configuration();

        assertEquals(
                120,
                rules.minPitSeconds()
        );

        assertEquals(
                10,
                rules.minStintMinutes()
        );

        assertEquals(
                30,
                rules.maxStintMinutes()
        );

        assertEquals(
                3,
                rules.minimumPitStops()
        );
    }

    @Test
    void shouldPreserveConfigurationAfterReconnection() {

        configureRace();

        simulateReconnection();

        configurationService.getConfiguration();

        restoreSameRace();

        LiveRaceConfigurationDto result =
                configurationService.getConfiguration();

        assertTrue(result.configured());

        assertSame(
                configuration,
                result.configuration()
        );
    }

    @Test
    void shouldPreserveSelectedTeamDuringReconnection() {

        selectMyTeam();

        simulateReconnection();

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
    void shouldRestoreSelectedTeamAfterReconnection() {

        selectMyTeam();

        simulateReconnection();

        myTeamService.getMyTeam();

        restoreSameRace();

        LiveMyTeamDto team =
                myTeamService.getMyTeam();

        assertTrue(team.selected());

        assertTrue(team.available());

        assertEquals(
                PARTICIPANT_ID,
                team.participantId()
        );

        assertEquals(
                "Team Fire",
                team.teamName()
        );
    }

    @Test
    void shouldUpdateTeamDataAfterReconnection() {

        selectMyTeam();

        simulateReconnection();

        myTeamService.getMyTeam();

        LiveParticipantSnapshot restoredSnapshot =
                new LiveParticipantSnapshot(
                        GENERATION,
                        TimingProviderType.PIXELCOM,
                        ConnectionStatus.CONNECTED,
                        SESSION_ID,
                        SESSION_NAME,
                        Instant.now(),
                        true,
                        List.of(
                                createParticipant(
                                        TimingProviderType.PIXELCOM,
                                        20,
                                        18
                                )
                        )
                );

        when(participantService.getParticipantSnapshot())
                .thenReturn(restoredSnapshot);

        LiveMyTeamDto team =
                myTeamService.getMyTeam();

        assertTrue(team.selected());

        assertTrue(team.available());

        assertEquals(20, team.kartNumber());

        assertEquals(18, team.totalLaps());
    }

    @Test
    void shouldRejectConfigurationDuringReconnection() {

        simulateReconnection();

        assertThrows(
                ResponseStatusException.class,
                this::configureRace
        );
    }

    @Test
    void shouldRejectTeamSelectionDuringReconnection() {

        simulateReconnection();

        assertThrows(
                ResponseStatusException.class,
                this::selectMyTeam
        );
    }

    @Test
    void shouldResetRaceStateWhenSessionIdChanges() {

        initializeRace();

        simulateReconnection();

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                "race-2",
                SESSION_NAME,
                true
        );

        assertFalse(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertFalse(
                myTeamService
                        .getMyTeam()
                        .selected()
        );
    }

    @Test
    void shouldResetRaceStateWhenGenerationChanges() {

        initializeRace();

        setSnapshot(
                GENERATION + 1,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                SESSION_ID,
                SESSION_NAME,
                true
        );

        assertFalse(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertFalse(
                myTeamService
                        .getMyTeam()
                        .selected()
        );
    }

    @Test
    void shouldResetRaceStateWhenProviderChanges() {

        initializeRace();

        setSnapshot(
                GENERATION,
                TimingProviderType.RACEFACER,
                ConnectionStatus.CONNECTED,
                SESSION_ID,
                SESSION_NAME,
                true
        );

        assertFalse(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertFalse(
                myTeamService
                        .getMyTeam()
                        .selected()
        );
    }

    @Test
    void shouldPreservePixelcomRaceWithoutSessionId() {

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                null,
                SESSION_NAME,
                true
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

        simulateReconnection();

        assertTrue(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertTrue(
                myTeamService
                        .getMyTeam()
                        .selected()
        );

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                null,
                SESSION_NAME,
                true
        );

        assertTrue(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertTrue(
                myTeamService
                        .getMyTeam()
                        .available()
        );
    }

    @Test
    void shouldResetPixelcomRaceWhenSessionNameChanges() {

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                null,
                SESSION_NAME,
                true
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

        simulateReconnection();

        setSnapshot(
                GENERATION,
                TimingProviderType.PIXELCOM,
                ConnectionStatus.CONNECTED,
                null,
                "New Endurance Race",
                true
        );

        assertFalse(
                configurationService
                        .getConfiguration()
                        .configured()
        );

        assertFalse(
                myTeamService
                        .getMyTeam()
                        .selected()
        );
    }
}