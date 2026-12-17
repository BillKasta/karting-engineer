package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveParticipantSnapshot;
import com.kartingengineer.app.dto.LiveRaceConfigurationDto;
import com.kartingengineer.app.dto.LiveRaceConfigurationRequest;
import com.kartingengineer.app.dto.LiveRacePreparationDto;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.ConnectionStatus;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LiveRacePreparationService {

    private final LiveRaceConfigurationDraftService draftService;
    private final LiveRaceConfigurationService configurationService;
    private final LiveRaceConfigurationValidator validator;
    private final LiveParticipantService participantService;
    private final DashboardModeService dashboardModeService;
    private final TimingProviderManager timingProviderManager;

    public LiveRacePreparationService(
            LiveRaceConfigurationDraftService draftService,
            LiveRaceConfigurationService configurationService,
            LiveRaceConfigurationValidator validator,
            LiveParticipantService participantService,
            DashboardModeService dashboardModeService,
            TimingProviderManager timingProviderManager) {

        this.draftService = draftService;
        this.configurationService = configurationService;
        this.validator = validator;
        this.participantService = participantService;
        this.dashboardModeService = dashboardModeService;
        this.timingProviderManager = timingProviderManager;
    }

    public LiveRacePreparationDto saveConfiguration(
            LiveRaceConfiguration configuration) {

        synchronized (timingProviderManager.getRaceLock()) {

            requireLiveMode();

            LiveRaceConfigurationDto active =
                    configurationService.getConfiguration();

            if (active.configured()) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Reset the active configuration first"
                );
            }

            draftService.saveDraft(configuration);

            return evaluateConfiguration();
        }
    }

    public LiveRacePreparationDto getPreparationState() {

        synchronized (timingProviderManager.getRaceLock()) {

            requireLiveMode();

            return evaluateConfiguration();
        }
    }

    public void clearDraft() {

        synchronized (timingProviderManager.getRaceLock()) {

            requireLiveMode();

            draftService.clearDraft();
        }
    }

    @Scheduled(fixedDelay = 500)
    public void activatePreparedConfiguration() {

        synchronized (timingProviderManager.getRaceLock()) {

            if (!dashboardModeService.isLiveMode()) {
                return;
            }

            if (!draftService.hasDraft()) {
                return;
            }

            evaluateConfiguration();
        }
    }

    private LiveRacePreparationDto evaluateConfiguration() {

        LiveRaceConfigurationDto active =
                configurationService.getConfiguration();

        if (active.configured()) {

            return new LiveRacePreparationDto(
                    LiveRacePreparationDto.Status.ACTIVE,
                    null,
                    active,
                    "Race configuration is active"
            );
        }

        LiveRaceConfiguration draft =
                draftService.getDraft().orElse(null);

        if (draft == null) {

            return new LiveRacePreparationDto(
                    LiveRacePreparationDto.Status.NOT_CONFIGURED,
                    null,
                    active,
                    "Race configuration required"
            );
        }

        LiveParticipantSnapshot snapshot =
                participantService.getParticipantSnapshot();

        if (snapshot.connectionStatus() != ConnectionStatus.CONNECTED
                || !snapshot.dataAvailable()
                || snapshot.participants().isEmpty()) {

            return new LiveRacePreparationDto(
                    LiveRacePreparationDto.Status.WAITING_FOR_RACE,
                    draft,
                    active,
                    "Configuration saved. Waiting for live race data."
            );
        }

        if (!hasFreshData(snapshot)) {

            return new LiveRacePreparationDto(
                    LiveRacePreparationDto.Status.VALIDATION_REQUIRED,
                    draft,
                    active,
                    "Configuration saved. Waiting for reliable timing data."
            );
        }

        try {

            validator.validateParticipants(
                    draft,
                    snapshot.participants()
            );

            LiveRaceConfigurationRequest request =
                    new LiveRaceConfigurationRequest(
                            snapshot.connectionGeneration(),
                            snapshot.sessionId(),
                            snapshot.sessionName(),
                            draft
                    );

            LiveRaceConfigurationDto activated =
                    configurationService.configure(request);

            if (!activated.configured()) {

                return new LiveRacePreparationDto(
                        LiveRacePreparationDto.Status.VALIDATION_REQUIRED,
                        draft,
                        activated,
                        "Waiting for configuration activation"
                );
            }

            draftService.clearDraft();

            return new LiveRacePreparationDto(
                    LiveRacePreparationDto.Status.ACTIVE,
                    null,
                    activated,
                    "Race configuration activated successfully"
            );

        } catch (ResponseStatusException exception) {

            return new LiveRacePreparationDto(
                    LiveRacePreparationDto.Status.CONFIGURATION_CONFLICT,
                    draft,
                    configurationService.getConfiguration(),
                    exception.getReason()
            );
        }
    }

    private boolean hasFreshData(
            LiveParticipantSnapshot snapshot) {

        return snapshot.connectionStatus() == ConnectionStatus.CONNECTED
                && snapshot.dataAvailable()
                && snapshot.providerType() != null
                && snapshot.receivedAt() != null
                && !snapshot.receivedAt().isAfter(
                        java.time.Instant.now()
                )
                && !snapshot.participants().isEmpty();
    }

    private void requireLiveMode() {

        if (!dashboardModeService.isLiveMode()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Select Live Mode first"
            );
        }
    }
}