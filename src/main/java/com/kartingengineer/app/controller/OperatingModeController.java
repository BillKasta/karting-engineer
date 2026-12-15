package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LiveConnectionRequest;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.OperatingMode;
import com.kartingengineer.app.provider.common.ProviderConnectionInfo;
import com.kartingengineer.app.provider.common.TimingProviderType;
import com.kartingengineer.app.service.DashboardModeService;
import com.kartingengineer.app.service.LiveConnectionService;
import com.kartingengineer.app.service.TimingProviderManager;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/mode")
public class OperatingModeController {

    private final LiveConnectionService liveConnectionService;

    private final DashboardModeService dashboardModeService;

    private final TimingProviderManager timingProviderManager;

    public OperatingModeController(
            LiveConnectionService liveConnectionService,
            DashboardModeService dashboardModeService,
            TimingProviderManager timingProviderManager) {

        this.liveConnectionService = liveConnectionService;

        this.dashboardModeService = dashboardModeService;

        this.timingProviderManager = timingProviderManager;
    }

    @GetMapping
    public ModeResponse getMode() {

        return new ModeResponse(
                dashboardModeService.getOperatingMode()
        );
    }

    @PostMapping
    public ModeResponse selectMode(
            @RequestBody ModeRequest request) {

        synchronized (timingProviderManager.getRaceLock()) {

            OperatingMode selectedMode =
                    dashboardModeService.selectMode(
                            request.operatingMode()
                    );

            if (selectedMode == OperatingMode.SIMULATION) {

                liveConnectionService.disconnect();
            }

            return new ModeResponse(selectedMode);
        }
    }

    @GetMapping("/providers")
    public List<TimingProviderType> getAvailableProviders() {

        return liveConnectionService.getAvailableProviders();
    }

    @PostMapping("/live/detect")
    public DetectionResponse detectProvider(
            @RequestBody LiveConnectionRequest request) {

        TimingProviderType providerType =
                liveConnectionService.detectProvider(
                        request.url()
                );

        boolean adapterAvailable =
                liveConnectionService
                        .getAvailableProviders()
                        .contains(providerType);

        return new DetectionResponse(
                providerType,
                adapterAvailable
        );
    }

    @PostMapping("/live/connect")
    public ProviderConnectionInfo connect(
            @RequestBody LiveConnectionRequest request) {

        synchronized (timingProviderManager.getRaceLock()) {

            if (!dashboardModeService.isLiveMode()) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Select Live Mode before connecting"
                );
            }

            return liveConnectionService.connect(
                    request.url()
            );
        }
    }

    @PostMapping("/live/disconnect")
    public ProviderConnectionInfo disconnect() {

        synchronized (timingProviderManager.getRaceLock()) {

            return liveConnectionService.disconnect();
        }
    }

    @GetMapping("/live/status")
    public ProviderConnectionInfo getConnectionStatus() {

        return liveConnectionService.getConnectionInfo();
    }

    @GetMapping("/live/snapshot")
    public ResponseEntity<LiveRaceSnapshot> getLatestSnapshot() {

        return liveConnectionService
                .getLatestSnapshot()
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.noContent().build()
                );
    }

    public record ModeRequest(

            OperatingMode operatingMode

    ) {
    }

    public record ModeResponse(

            OperatingMode operatingMode

    ) {
    }

    public record DetectionResponse(

            TimingProviderType providerType,

            boolean adapterAvailable

    ) {
    }
}