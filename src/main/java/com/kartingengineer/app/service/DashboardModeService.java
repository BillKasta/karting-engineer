package com.kartingengineer.app.service;

import com.kartingengineer.app.model.RaceStatus;
import com.kartingengineer.app.provider.common.OperatingMode;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DashboardModeService {

    private final TimingProviderManager timingProviderManager;

    private OperatingMode operatingMode =
            OperatingMode.SIMULATION;

    public DashboardModeService(
            TimingProviderManager timingProviderManager) {

        this.timingProviderManager =
                timingProviderManager;
    }

    public OperatingMode getOperatingMode() {

        synchronized (timingProviderManager.getRaceLock()) {

            return operatingMode;
        }
    }

    public OperatingMode selectMode(
            OperatingMode requestedMode) {

        if (requestedMode == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Operating mode is required"
            );
        }

        synchronized (timingProviderManager.getRaceLock()) {

            if (operatingMode == requestedMode) {

                return operatingMode;
            }

            RaceStatus simulationStatus =
                    timingProviderManager
                            .getRace()
                            .getStatus();

            if (simulationStatus == RaceStatus.RUNNING
                    || simulationStatus == RaceStatus.PAUSED) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Reset the simulation before changing mode"
                );
            }

            operatingMode = requestedMode;

            return operatingMode;
        }
    }

    public boolean isSimulationMode() {

        return getOperatingMode()
                == OperatingMode.SIMULATION;
    }

    public boolean isLiveMode() {

        return getOperatingMode()
                == OperatingMode.LIVE;
    }
}