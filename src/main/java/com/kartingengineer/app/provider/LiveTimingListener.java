package com.kartingengineer.app.provider;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.LiveRaceSnapshot;

public interface LiveTimingListener {

    void onSnapshot(
            LiveRaceSnapshot snapshot
    );

    void onConnectionStatusChanged(
            ConnectionStatus status,
            String message
    );
}