package com.kartingengineer.app.provider;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.DetectedTimingProvider;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.TimingProviderType;

import java.util.Optional;

public interface LiveTimingProvider extends AutoCloseable {

    TimingProviderType getProviderType();

    void connect(
            DetectedTimingProvider connection,
            LiveTimingListener listener
    );

    void disconnect();

    ConnectionStatus getConnectionStatus();

    Optional<LiveRaceSnapshot> getLatestSnapshot();

    default boolean isConnected() {

        return getConnectionStatus()
                == ConnectionStatus.CONNECTED;
    }

    @Override
    default void close() {

        disconnect();
    }
}