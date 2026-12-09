package com.kartingengineer.app.provider.common;

import java.time.Instant;
import java.util.Objects;

public record ProviderConnectionInfo(

        OperatingMode operatingMode,

        TimingProviderType providerType,

        ConnectionStatus status,

        Instant connectedAt,

        Instant lastUpdateAt,

        String message

) {

    public ProviderConnectionInfo {

        Objects.requireNonNull(
                operatingMode,
                "Operating mode is required"
        );

        Objects.requireNonNull(
                providerType,
                "Provider type is required"
        );

        Objects.requireNonNull(
                status,
                "Connection status is required"
        );
    }
}