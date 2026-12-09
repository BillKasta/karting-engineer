package com.kartingengineer.app.provider.common;

import java.net.URI;
import java.util.Objects;

public record DetectedTimingProvider(

        TimingProviderType providerType,

        URI liveTimingUri,

        String connectionIdentifier

) {

    public DetectedTimingProvider {

        Objects.requireNonNull(
                providerType,
                "Provider type is required"
        );

        Objects.requireNonNull(
                liveTimingUri,
                "Live timing URI is required"
        );

        if (providerType == TimingProviderType.SIMULATION) {

            throw new IllegalArgumentException(
                    "Simulation is not a live timing provider"
            );
        }

        if (connectionIdentifier == null
                || connectionIdentifier.isBlank()) {

            throw new IllegalArgumentException(
                    "Connection identifier is required"
            );
        }
    }

    @Override
    public String toString() {

        return "DetectedTimingProvider[providerType="
                + providerType
                + "]";
    }
}