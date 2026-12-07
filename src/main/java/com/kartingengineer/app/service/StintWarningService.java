package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.StintStatusDto;
import com.kartingengineer.app.dto.StintWarningDto;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.model.StintStatus;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class StintWarningService {

    private static final long TWO_MINUTES_MILLIS =
            120_000L;

    private static final long ONE_MINUTE_MILLIS =
            60_000L;

    private final SimulationService simulationService;

    private final RaceConfigurationService
            raceConfigurationService;

    private final StintMonitoringService
            stintMonitoringService;

    private RaceConfiguration observedConfiguration;

    private String raceSessionId;

    public StintWarningService(
            SimulationService simulationService,
            RaceConfigurationService raceConfigurationService,
            StintMonitoringService stintMonitoringService) {

        this.simulationService = simulationService;

        this.raceConfigurationService =
                raceConfigurationService;

        this.stintMonitoringService =
                stintMonitoringService;
    }

    public List<StintWarningDto> getMyTeamWarnings() {

        RaceSimulationEngine engine =
                simulationService.getEngine();

        synchronized (engine) {

            RaceConfiguration configuration =
                    raceConfigurationService
                            .getConfiguration();

            updateRaceSession(configuration);

            if (configuration == null
                    || configuration.maxStintMinutes() == null) {

                return List.of();
            }

            StintStatusDto stint =
                    stintMonitoringService
                            .getMyTeamStint();

            if (!stint.visible()
                    || stint.maximumMillis() == null
                    || stint.inPit()) {

                return List.of();
            }

            RaceStatus raceStatus =
                    engine.getRace().getStatus();

            if (raceStatus != RaceStatus.RUNNING
                    && raceStatus != RaceStatus.PAUSED) {

                return List.of();
            }

            List<StintWarningDto> warnings =
                    new ArrayList<>();

            long maximumMillis =
                    stint.maximumMillis();

            addWarningIfReached(

                    warnings,

                    stint,

                    maximumMillis - TWO_MINUTES_MILLIS,

                    StintStatus.TWO_MINUTES_REMAINING,

                    "Two-minute maximum stint warning."
            );

            addWarningIfReached(

                    warnings,

                    stint,

                    maximumMillis - ONE_MINUTE_MILLIS,

                    StintStatus.ONE_MINUTE_REMAINING,

                    "One-minute maximum stint warning."
            );

            addWarningIfReached(

                    warnings,

                    stint,

                    maximumMillis,

                    StintStatus.MAXIMUM_REACHED,

                    "Maximum stint time reached."
            );

            return List.copyOf(warnings);
        }
    }

    private void addWarningIfReached(
            List<StintWarningDto> warnings,
            StintStatusDto stint,
            long triggerStintMillis,
            StintStatus warningType,
            String message) {

        if (triggerStintMillis < 0
                || stint.elapsedMillis() < triggerStintMillis) {

            return;
        }

        String warningId =

                raceSessionId

                        + ":" + stint.teamId()

                        + ":" + stint.stintNumber()

                        + ":" + warningType.name();

        long remainingMillis = Math.max(

                0L,

                stint.maximumMillis()
                        - stint.elapsedMillis()
        );

        StintWarningDto warning =
                new StintWarningDto(

                        warningId,

                        stint.teamId(),

                        stint.teamName(),

                        stint.kartNumber(),

                        stint.stintNumber(),

                        warningType,

                        stint.elapsedMillis(),

                        stint.maximumMillis(),

                        remainingMillis,

                        triggerStintMillis,

                        message
                );

        warnings.add(warning);
    }

    private void updateRaceSession(
            RaceConfiguration configuration) {

        if (observedConfiguration != configuration) {

            observedConfiguration = configuration;

            raceSessionId = configuration == null

                    ? null

                    : UUID.randomUUID().toString();
        }
    }
}