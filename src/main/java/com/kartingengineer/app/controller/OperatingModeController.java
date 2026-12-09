package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.LiveConnectionRequest;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.OperatingMode;
import com.kartingengineer.app.provider.common.ProviderConnectionInfo;
import com.kartingengineer.app.provider.common.TimingProviderType;
import com.kartingengineer.app.service.LiveConnectionService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/mode")
public class OperatingModeController {

    private final LiveConnectionService liveConnectionService;

    public OperatingModeController(
            LiveConnectionService liveConnectionService) {

        this.liveConnectionService = liveConnectionService;
    }

    @GetMapping
    public ModeResponse getMode() {

        return new ModeResponse(
                liveConnectionService.getOperatingMode()
        );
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

        return liveConnectionService.connect(
                request.url()
        );
    }

    @PostMapping("/live/disconnect")
    public ProviderConnectionInfo disconnect() {

        return liveConnectionService.disconnect();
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