package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.TimingProviderDetector;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class LiveConnectionServiceTest {

    private static final String RACEFACER_URL =
            "https://live.racefacer.com/kartplanet";

    private final TimingProviderDetector detector =
            new TimingProviderDetector();

    @Test
    void shouldStartInSimulationMode() {

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of()
                );

        assertEquals(
                OperatingMode.SIMULATION,
                service.getOperatingMode()
        );

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                service.getConnectionInfo().status()
        );
    }

    @Test
    void shouldDetectProviderWithoutAdapter() {

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of()
                );

        assertEquals(
                TimingProviderType.RACEFACER,
                service.detectProvider(RACEFACER_URL)
        );
    }

    @Test
    void shouldRejectInvalidUrl() {

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of()
                );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.connect(
                                "https://example.com"
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectUnavailableAdapter() {

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of()
                );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.connect(RACEFACER_URL)
                );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );
    }

    @Test
    void shouldConnectToRegisteredAdapter() {

        FakeProvider provider = new FakeProvider();

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of(provider)
                );

        ProviderConnectionInfo info =
                service.connect(RACEFACER_URL);

        assertEquals(
                ConnectionStatus.CONNECTED,
                info.status()
        );

        assertEquals(
                TimingProviderType.RACEFACER,
                info.providerType()
        );

        assertNotNull(info.connectedAt());

        assertEquals(
                OperatingMode.SIMULATION,
                service.getOperatingMode()
        );
    }

    @Test
    void shouldReceiveSnapshot() {

        FakeProvider provider = new FakeProvider();

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of(provider)
                );

        service.connect(RACEFACER_URL);

        LiveRaceSnapshot snapshot =
                createSnapshot();

        provider.listener.onSnapshot(snapshot);

        assertEquals(
                snapshot,
                service.getLatestSnapshot().orElseThrow()
        );

        assertEquals(
                snapshot.receivedAt(),
                service.getConnectionInfo().lastUpdateAt()
        );
    }

    @Test
    void shouldClearSnapshotOnDisconnect() {

        FakeProvider provider = new FakeProvider();

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of(provider)
                );

        service.connect(RACEFACER_URL);

        provider.listener.onSnapshot(createSnapshot());

        service.disconnect();

        assertTrue(
                service.getLatestSnapshot().isEmpty()
        );

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                service.getConnectionInfo().status()
        );
    }

    @Test
    void shouldIgnoreUpdatesFromPreviousConnection() {

        FakeProvider provider = new FakeProvider();

        LiveConnectionService service =
                new LiveConnectionService(
                        detector,
                        List.of(provider)
                );

        service.connect(RACEFACER_URL);

        LiveTimingListener oldListener =
                provider.listener;

        service.disconnect();

        service.connect(RACEFACER_URL);

        oldListener.onSnapshot(createSnapshot());

        assertTrue(
                service.getLatestSnapshot().isEmpty()
        );

        oldListener.onConnectionStatusChanged(
                ConnectionStatus.ERROR,
                "Old connection"
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                service.getConnectionInfo().status()
        );
    }

    private LiveRaceSnapshot createSnapshot() {

        return new LiveRaceSnapshot(
                TimingProviderType.RACEFACER,
                "test-session",
                "Test Race",
                LiveSessionType.RACE,
                LiveSessionStatus.RUNNING,
                600_000L,
                100_000L,
                500_000L,
                null,
                Instant.now(),
                List.of()
        );
    }

    private static class FakeProvider
            implements LiveTimingProvider {

        private LiveTimingListener listener;

        private ConnectionStatus status =
                ConnectionStatus.DISCONNECTED;

        @Override
        public TimingProviderType getProviderType() {

            return TimingProviderType.RACEFACER;
        }

        @Override
        public void connect(
                DetectedTimingProvider connection,
                LiveTimingListener listener) {

            this.listener = listener;

            status = ConnectionStatus.CONNECTED;

            listener.onConnectionStatusChanged(
                    status,
                    "Connected"
            );
        }

        @Override
        public void disconnect() {

            status = ConnectionStatus.DISCONNECTED;

            if (listener != null) {

                listener.onConnectionStatusChanged(
                        status,
                        "Disconnected"
                );
            }
        }

        @Override
        public ConnectionStatus getConnectionStatus() {

            return status;
        }

        @Override
        public Optional<LiveRaceSnapshot> getLatestSnapshot() {

            return Optional.empty();
        }
    }
}