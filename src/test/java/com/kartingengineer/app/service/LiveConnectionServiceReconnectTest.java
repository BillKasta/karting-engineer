package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.TimingProviderDetector;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveConnectionServiceReconnectTest {

    private LiveConnectionService connectionService;

    private LiveTimingProvider provider;

    private TimingProviderDetector detector;

    private LiveLapHistoryService lapHistoryService;

    private LiveTimingListener listener;

    private static final String TEST_URL =
            "https://livetiming.pixelcom.io/livetiming/?token=test";

    @BeforeEach
    void setUp() {

        provider = mock(LiveTimingProvider.class);

        detector = mock(TimingProviderDetector.class);

        lapHistoryService =
                mock(LiveLapHistoryService.class);

        DetectedTimingProvider detected =
                mock(DetectedTimingProvider.class);

        when(provider.getProviderType())
                .thenReturn(TimingProviderType.PIXELCOM);

        when(detected.providerType())
                .thenReturn(TimingProviderType.PIXELCOM);

        when(detector.detect(TEST_URL))
                .thenReturn(detected);

        connectionService =
                new LiveConnectionService(
                        detector,
                        List.of(provider),
                        lapHistoryService
                );

        connectionService.connect(TEST_URL);

        ArgumentCaptor<LiveTimingListener> captor =
                ArgumentCaptor.forClass(
                        LiveTimingListener.class
                );

        verify(provider).connect(
                eq(detected),
                captor.capture()
        );

        listener = captor.getValue();

        listener.onConnectionStatusChanged(
                ConnectionStatus.CONNECTED,
                "Connected"
        );

        clearInvocations(lapHistoryService);
    }

    private LiveRaceSnapshot createSnapshot(
            Instant receivedAt) {

        LiveRaceSnapshot snapshot =
                mock(LiveRaceSnapshot.class);

        when(snapshot.providerType())
                .thenReturn(TimingProviderType.PIXELCOM);

        when(snapshot.receivedAt())
                .thenReturn(receivedAt);

        return snapshot;
    }

    private long getGeneration() {

        return connectionService
                .getConnectionState()
                .connectionGeneration();
    }

    private void startReconnection() {

        listener.onConnectionStatusChanged(
                ConnectionStatus.RECONNECTING,
                "Reconnecting"
        );
    }

    @Test
    void shouldEnterReconnectingState() {

        startReconnection();

        assertEquals(
                ConnectionStatus.RECONNECTING,
                connectionService
                        .getConnectionInfo()
                        .status()
        );
    }

    @Test
    void shouldPreserveConnectionGeneration() {

        long originalGeneration =
                getGeneration();

        startReconnection();

        assertEquals(
                originalGeneration,
                getGeneration()
        );

        listener.onConnectionStatusChanged(
                ConnectionStatus.CONNECTED,
                "Reconnected"
        );

        assertEquals(
                originalGeneration,
                getGeneration()
        );
    }

    @Test
    void shouldPreserveLastSnapshotDuringReconnection() {

        LiveRaceSnapshot snapshot =
                createSnapshot(Instant.now());

        listener.onSnapshot(snapshot);

        startReconnection();

        assertSame(
                snapshot,
                connectionService
                        .getLatestSnapshot()
                        .orElseThrow()
        );
    }

    @Test
    void shouldNotClearLapHistoryDuringReconnection() {

        LiveRaceSnapshot snapshot =
                createSnapshot(Instant.now());

        listener.onSnapshot(snapshot);

        startReconnection();

        verify(
                lapHistoryService,
                never()
        ).clear(anyLong());

        listener.onConnectionStatusChanged(
                ConnectionStatus.CONNECTED,
                "Reconnected"
        );

        verify(
                lapHistoryService,
                never()
        ).clear(anyLong());
    }

    @Test
    void shouldPreserveLastUpdateTimestamp() {

        Instant receivedAt =
                Instant.now();

        LiveRaceSnapshot snapshot =
                createSnapshot(receivedAt);

        listener.onSnapshot(snapshot);

        startReconnection();

        assertEquals(
                receivedAt,
                connectionService
                        .getConnectionInfo()
                        .lastUpdateAt()
        );
    }

    @Test
    void shouldAcceptNewSnapshotAfterReconnection() {

        Instant firstTime =
                Instant.now().minusSeconds(10);

        Instant secondTime =
                Instant.now();

        LiveRaceSnapshot firstSnapshot =
                createSnapshot(firstTime);

        LiveRaceSnapshot secondSnapshot =
                createSnapshot(secondTime);

        long generation =
                getGeneration();

        listener.onSnapshot(firstSnapshot);

        startReconnection();

        listener.onSnapshot(secondSnapshot);

        listener.onConnectionStatusChanged(
                ConnectionStatus.CONNECTED,
                "Reconnected"
        );

        assertSame(
                secondSnapshot,
                connectionService
                        .getLatestSnapshot()
                        .orElseThrow()
        );

        assertEquals(
                secondTime,
                connectionService
                        .getConnectionInfo()
                        .lastUpdateAt()
        );

        assertEquals(
                generation,
                getGeneration()
        );

        verify(lapHistoryService)
                .acceptSnapshot(
                        generation,
                        firstSnapshot
                );

        verify(lapHistoryService)
                .acceptSnapshot(
                        generation,
                        secondSnapshot
                );

        verify(
                lapHistoryService,
                never()
        ).clear(anyLong());
    }

    @Test
    void shouldRejectOlderSnapshotAfterReconnection() {

        Instant now =
                Instant.now();

        LiveRaceSnapshot currentSnapshot =
                createSnapshot(now);

        LiveRaceSnapshot olderSnapshot =
                createSnapshot(now.minusSeconds(30));

        listener.onSnapshot(currentSnapshot);

        startReconnection();

        listener.onSnapshot(olderSnapshot);

        assertSame(
                currentSnapshot,
                connectionService
                        .getLatestSnapshot()
                        .orElseThrow()
        );

        verify(
                lapHistoryService,
                never()
        ).acceptSnapshot(
                anyLong(),
                same(olderSnapshot)
        );
    }

    @Test
    void shouldClearStateAfterManualDisconnect() {

        LiveRaceSnapshot snapshot =
                createSnapshot(Instant.now());

        listener.onSnapshot(snapshot);

        long originalGeneration =
                getGeneration();

        startReconnection();

        connectionService.disconnect();

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                connectionService
                        .getConnectionInfo()
                        .status()
        );

        assertTrue(
                connectionService
                        .getLatestSnapshot()
                        .isEmpty()
        );

        assertTrue(
                getGeneration() > originalGeneration
        );

        verify(lapHistoryService)
                .clear(getGeneration());
    }

    @Test
    void shouldIgnoreOldWorkerAfterManualDisconnect() {

        startReconnection();

        connectionService.disconnect();

        LiveRaceSnapshot lateSnapshot =
                createSnapshot(Instant.now());

        listener.onSnapshot(lateSnapshot);

        listener.onConnectionStatusChanged(
                ConnectionStatus.CONNECTED,
                "Late connection update"
        );

        assertTrue(
                connectionService
                        .getLatestSnapshot()
                        .isEmpty()
        );

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                connectionService
                        .getConnectionInfo()
                        .status()
        );

        verify(
                lapHistoryService,
                never()
        ).acceptSnapshot(
                anyLong(),
                same(lateSnapshot)
        );
    }
}