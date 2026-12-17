package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.OperatingMode;
import com.kartingengineer.app.provider.common.ProviderConnectionInfo;

import java.time.Instant;

public final class LiveDataAvailabilityPolicy {

    private LiveDataAvailabilityPolicy() {
    }

    // ==================================================
    // RACE DATA AVAILABILITY
    // ==================================================

    public static boolean isAvailable(
            ProviderConnectionInfo connectionInfo,
            LiveRaceSnapshot snapshot) {

        return isAvailable(
                connectionInfo,
                snapshot,
                Instant.now()
        );
    }

    public static boolean isAvailable(
            ProviderConnectionInfo connectionInfo,
            LiveRaceSnapshot snapshot,
            Instant now) {

        if (connectionInfo == null
                || snapshot == null
                || now == null) {

            return false;
        }

        // Only applicable to Live Mode.

        if (connectionInfo.operatingMode()
                != OperatingMode.LIVE) {

            return false;
        }

        // The provider must report a usable connection.

        if (connectionInfo.status()
                != ConnectionStatus.CONNECTED) {

            return false;
        }

        // Prevent mixing data from different providers.

        if (connectionInfo.providerType() == null

                || snapshot.providerType() == null

                || connectionInfo.providerType()
                != snapshot.providerType()) {

            return false;
        }

        // A race snapshot must contain participants.

        if (snapshot.entries() == null
                || snapshot.entries().isEmpty()) {

            return false;
        }

        // Reject missing or future snapshot timestamps.

        if (snapshot.receivedAt() == null

                || snapshot.receivedAt().isAfter(now)) {

            return false;
        }

        /*
         * Do not reject an accepted race snapshot
         * solely because no new lap has been recorded.
         *
         * Connection health and data integrity must
         * be maintained by the provider adapter.
         */

        return true;
    }
}