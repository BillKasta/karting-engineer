package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveRacePreparationServiceTest {

    private LiveRaceConfigurationDraftService draftService;
    private LiveRaceConfigurationService configurationService;
    private LiveParticipantService participantService;
    private DashboardModeService dashboardModeService;
    private TimingProviderManager timingProviderManager;

    private LiveRacePreparationService service;

    @BeforeEach
    void setUp() {

        LiveRaceConfigurationValidator validator =
                new LiveRaceConfigurationValidator();

        draftService =
                new LiveRaceConfigurationDraftService(validator);

        configurationService =
                mock(LiveRaceConfigurationService.class);

        participantService =
                mock(LiveParticipantService.class);

        dashboardModeService =
                mock(DashboardModeService.class);

        timingProviderManager =
                mock(TimingProviderManager.class);

        when(timingProviderManager.getRaceLock())
                .thenReturn(new Object());

        when(dashboardModeService.isLiveMode())
                .thenReturn(true);

        when(configurationService.getConfiguration())
                .thenReturn(
                        new LiveRaceConfigurationDto(
                                false,
                                1L,
                                TimingProviderType.PIXELCOM,
                                null,
                                null,
                                null
                        )
                );

        service = new LiveRacePreparationService(
                draftService,
                configurationService,
                validator,
                participantService,
                dashboardModeService,
                timingProviderManager
        );

        configureParticipants(
                ConnectionStatus.DISCONNECTED,
                false,
                Instant.now(),
                List.of()
        );
    }

    private LiveRaceConfiguration validConfiguration() {

        return new LiveRaceConfiguration(
                1,
                15,
                30,
                120,
                5,
                List.of(List.of(13, 22, 23))
        );
    }

    private LiveParticipantDto createParticipant(int kartNumber) {

        return new LiveParticipantDto(
                TimingProviderType.PIXELCOM,
                "29",
                "Team Alpha",
                null,
                1,
                kartNumber,
                10,
                53000L,
                52000L,
                false
        );
    }

    private void configureParticipants(
            ConnectionStatus status,
            boolean available,
            Instant timestamp,
            List<LiveParticipantDto> participants) {

        when(participantService.getParticipantSnapshot())
                .thenReturn(
                        new LiveParticipantSnapshot(
                                1L,
                                TimingProviderType.PIXELCOM,
                                status,
                                "race-1",
                                "Endurance Race",
                                timestamp,
                                available,
                                participants
                        )
                );
    }

    private LiveRaceConfigurationDto activeConfiguration() {

        return new LiveRaceConfigurationDto(
                true,
                1L,
                TimingProviderType.PIXELCOM,
                "race-1",
                "Endurance Race",
                validConfiguration()
        );
    }

    @Test
    void shouldInitiallyBeNotConfigured() {

        LiveRacePreparationDto result =
                service.getPreparationState();

        assertEquals(
                LiveRacePreparationDto.Status.NOT_CONFIGURED,
                result.status()
        );
    }

    @Test
    void shouldSaveBeforeConnection() {

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.WAITING_FOR_RACE,
                result.status()
        );

        assertTrue(draftService.hasDraft());

        verify(configurationService, never())
                .configure(any());
    }

    @Test
    void shouldSaveBeforeRaceStarts() {

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now(),
                List.of()
        );

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.WAITING_FOR_RACE,
                result.status()
        );

        assertTrue(draftService.hasDraft());
    }

    @Test
    void shouldActivateDuringLiveRace() {

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now(),
                List.of(createParticipant(21))
        );

        when(configurationService.configure(any()))
                .thenReturn(activeConfiguration());

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.ACTIVE,
                result.status()
        );

        assertFalse(draftService.hasDraft());

        verify(configurationService)
                .configure(any());
    }

    @Test
    void shouldAutomaticallyActivateSavedConfiguration() {

        service.saveConfiguration(
                validConfiguration()
        );

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now(),
                List.of(createParticipant(21))
        );

        when(configurationService.configure(any()))
                .thenReturn(activeConfiguration());

        service.activatePreparedConfiguration();

        assertFalse(draftService.hasDraft());

        verify(configurationService)
                .configure(any());
    }

    @Test
    void shouldDetectActiveKartConflict() {

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now(),
                List.of(createParticipant(13))
        );

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.CONFIGURATION_CONFLICT,
                result.status()
        );

        assertTrue(draftService.hasDraft());

        verify(configurationService, never())
                .configure(any());
    }

    @Test
    void shouldActivateConfigurationDuringRaceDataSilence() {

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now().minusSeconds(120),
                List.of(createParticipant(21))
        );

        when(configurationService.configure(any()))
                .thenReturn(activeConfiguration());

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.ACTIVE,
                result.status()
        );

        assertTrue(
                result.activeConfiguration().configured()
        );

        assertFalse(draftService.hasDraft());

        verify(configurationService)
                .configure(any());
    }

    @Test
    void shouldNotActivateConfigurationWhileStale() {

        configureParticipants(
                ConnectionStatus.STALE,
                true,
                Instant.now().minusSeconds(1),
                List.of(createParticipant(21))
        );

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.WAITING_FOR_RACE,
                result.status()
        );

        assertTrue(draftService.hasDraft());

        verify(configurationService, never())
                .configure(any());
    }

    @Test
    void shouldRejectFutureSnapshotForActivation() {

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now().plusSeconds(120),
                List.of(createParticipant(21))
        );

        LiveRacePreparationDto result =
                service.saveConfiguration(
                        validConfiguration()
                );

        assertEquals(
                LiveRacePreparationDto.Status.VALIDATION_REQUIRED,
                result.status()
        );

        assertTrue(draftService.hasDraft());

        verify(configurationService, never())
                .configure(any());
    }

    @Test
    void shouldNotActivateInSimulationMode() {

        draftService.saveDraft(validConfiguration());

        when(dashboardModeService.isLiveMode())
                .thenReturn(false);

        service.activatePreparedConfiguration();

        verify(configurationService, never())
                .configure(any());

        assertTrue(draftService.hasDraft());
    }

    @Test
    void shouldRejectSavingInSimulationMode() {

        when(dashboardModeService.isLiveMode())
                .thenReturn(false);

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveConfiguration(
                        validConfiguration()
                )
        );
    }

    @Test
    void shouldRejectReplacingActiveConfiguration() {

        when(configurationService.getConfiguration())
                .thenReturn(activeConfiguration());

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveConfiguration(
                        validConfiguration()
                )
        );
    }

    @Test
    void shouldAllowCorrectingConflictingDraft() {

        configureParticipants(
                ConnectionStatus.CONNECTED,
                true,
                Instant.now(),
                List.of(createParticipant(13))
        );

        service.saveConfiguration(
                validConfiguration()
        );

        LiveRaceConfiguration corrected =
                new LiveRaceConfiguration(
                        1,
                        15,
                        30,
                        120,
                        5,
                        List.of(List.of(24, 25, 26))
                );

        when(configurationService.configure(any()))
                .thenReturn(
                        new LiveRaceConfigurationDto(
                                true,
                                1L,
                                TimingProviderType.PIXELCOM,
                                "race-1",
                                "Endurance Race",
                                corrected
                        )
                );

        LiveRacePreparationDto result =
                service.saveConfiguration(corrected);

        assertEquals(
                LiveRacePreparationDto.Status.ACTIVE,
                result.status()
        );

        assertFalse(draftService.hasDraft());

        assertEquals(
                corrected,
                result.activeConfiguration().configuration()
        );
    }

    @Test
    void shouldClearPreparedConfiguration() {

        service.saveConfiguration(
                validConfiguration()
        );

        service.clearDraft();

        assertFalse(draftService.hasDraft());

        assertEquals(
                LiveRacePreparationDto.Status.NOT_CONFIGURED,
                service.getPreparationState().status()
        );
    }
}
