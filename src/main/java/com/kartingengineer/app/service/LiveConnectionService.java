package com.kartingengineer.app.service;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.TimingProviderDetector;
import com.kartingengineer.app.provider.common.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class LiveConnectionService {

    private final TimingProviderDetector detector;

    private final LiveLapHistoryService liveLapHistoryService;

    private final Map<TimingProviderType, LiveTimingProvider>
            providers = new EnumMap<>(TimingProviderType.class);

    private final Object stateLock = new Object();

    private LiveTimingProvider connectedProvider;

    private LiveRaceSnapshot latestSnapshot;

    private long connectionGeneration;

    private ProviderConnectionInfo connectionInfo =
            disconnectedInfo();

    @Autowired
    public LiveConnectionService(
            TimingProviderDetector detector,
            List<LiveTimingProvider> availableProviders,
            LiveLapHistoryService liveLapHistoryService) {

        this.detector = detector;

        this.liveLapHistoryService =
                liveLapHistoryService;

        for (LiveTimingProvider provider : availableProviders) {

            TimingProviderType type =
                    provider.getProviderType();

            if (type == TimingProviderType.SIMULATION) {

                throw new IllegalStateException(
                        "Simulation cannot be registered as a live adapter"
                );
            }

            if (providers.putIfAbsent(type, provider) != null) {

                throw new IllegalStateException(
                        "Duplicate live timing adapter: " + type
                );
            }
        }
    }

    public LiveConnectionService(
            TimingProviderDetector detector,
            List<LiveTimingProvider> availableProviders) {

        this(
                detector,
                availableProviders,
                new LiveLapHistoryService()
        );
    }

    public OperatingMode getOperatingMode() {

        return OperatingMode.SIMULATION;
    }

    public List<TimingProviderType> getAvailableProviders() {

        return List.copyOf(providers.keySet());
    }

    public TimingProviderType detectProvider(String url) {

        return detectConnection(url).providerType();
    }

    private DetectedTimingProvider detectConnection(
            String url) {

        try {

            return detector.detect(url);

        } catch (IllegalArgumentException exception) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid or unsupported live timing URL"
            );
        }
    }

    public synchronized ProviderConnectionInfo connect(
            String url) {

        DetectedTimingProvider connection =
                detectConnection(url);

        LiveTimingProvider provider =
                providers.get(connection.providerType());

        if (provider == null) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The selected live timing adapter is not available"
            );
        }

        ProviderConnectionInfo disconnected =
                disconnect();

        if (disconnected.status() == ConnectionStatus.ERROR) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Previous provider could not be disconnected"
            );
        }

        final long generation;

        synchronized (stateLock) {

            generation = ++connectionGeneration;

            connectedProvider = provider;

            latestSnapshot = null;

            liveLapHistoryService.clear(generation);

            connectionInfo = new ProviderConnectionInfo(

                    OperatingMode.LIVE,

                    connection.providerType(),

                    ConnectionStatus.CONNECTING,

                    null,

                    null,

                    "Connecting to live timing provider"
            );
        }

        try {

            provider.connect(
                    connection,
                    createListener(
                            generation,
                            connection.providerType()
                    )
            );

        } catch (RuntimeException exception) {

            synchronized (stateLock) {

                ++connectionGeneration;

                latestSnapshot = null;

                liveLapHistoryService.clear(
                        connectionGeneration
                );

                connectionInfo = new ProviderConnectionInfo(

                        OperatingMode.LIVE,

                        connection.providerType(),

                        ConnectionStatus.ERROR,

                        null,

                        null,

                        "Live timing connection failed"
                );
            }

            try {

                provider.disconnect();

                synchronized (stateLock) {

                    connectedProvider = null;
                }

            } catch (RuntimeException ignored) {

            }

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Live timing connection failed"
            );
        }

        return getConnectionInfo();
    }

    private LiveTimingListener createListener(
            long generation,
            TimingProviderType providerType) {

        return new LiveTimingListener() {

            @Override
            public void onSnapshot(
                    LiveRaceSnapshot snapshot) {

                if (snapshot == null
                        || snapshot.providerType() != providerType) {

                    return;
                }

                synchronized (stateLock) {

                    if (generation != connectionGeneration) {

                        return;
                    }

                    if (latestSnapshot != null
                            && snapshot.receivedAt().isBefore(
                            latestSnapshot.receivedAt()
                    )) {

                        return;
                    }

                    liveLapHistoryService.acceptSnapshot(

                            generation,

                            snapshot
                    );

                    latestSnapshot = snapshot;

                    connectionInfo = new ProviderConnectionInfo(

                            OperatingMode.LIVE,

                            providerType,

                            connectionInfo.status(),

                            connectionInfo.connectedAt(),

                            snapshot.receivedAt(),

                            connectionInfo.message()
                    );
                }
            }

            @Override
            public void onConnectionStatusChanged(
                    ConnectionStatus status,
                    String message) {

                if (status == null) {

                    return;
                }

                synchronized (stateLock) {

                    if (generation != connectionGeneration) {

                        return;
                    }

                    Instant connectedAt =
                            connectionInfo.connectedAt();

                    if (status == ConnectionStatus.CONNECTED
                            && connectionInfo.status()
                            != ConnectionStatus.CONNECTED) {

                        connectedAt = Instant.now();
                    }

                    connectionInfo = new ProviderConnectionInfo(

                            OperatingMode.LIVE,

                            providerType,

                            status,

                            connectedAt,

                            connectionInfo.lastUpdateAt(),

                            statusMessage(status)
                    );
                }
            }
        };
    }

    public synchronized ProviderConnectionInfo disconnect() {

        LiveTimingProvider previousProvider;

        synchronized (stateLock) {

            ++connectionGeneration;

            previousProvider = connectedProvider;

            latestSnapshot = null;

            liveLapHistoryService.clear(
                    connectionGeneration
            );

            connectionInfo = disconnectedInfo();
        }

        if (previousProvider != null) {

            try {

                previousProvider.disconnect();

                synchronized (stateLock) {

                    connectedProvider = null;
                }

            } catch (RuntimeException exception) {

                synchronized (stateLock) {

                    connectionInfo =
                            new ProviderConnectionInfo(

                                    OperatingMode.LIVE,

                                    previousProvider.getProviderType(),

                                    ConnectionStatus.ERROR,

                                    null,

                                    null,

                                    "Provider disconnection failed"
                            );
                }
            }
        }

        return getConnectionInfo();
    }

    public ProviderConnectionInfo getConnectionInfo() {

        synchronized (stateLock) {

            return connectionInfo;
        }
    }

    public Optional<LiveRaceSnapshot> getLatestSnapshot() {

        synchronized (stateLock) {

            return Optional.ofNullable(latestSnapshot);
        }
    }

    public LiveConnectionState getConnectionState() {

        synchronized (stateLock) {

            return new LiveConnectionState(

                    connectionGeneration,

                    connectionInfo,

                    latestSnapshot
            );
        }
    }

    public Instant getObservedLapStart(
            long generation,
            LiveRaceSnapshot snapshot,
            String participantId,
            Integer lapNumber) {

        synchronized (stateLock) {

            if (generation != connectionGeneration
                    || snapshot != latestSnapshot
                    || connectionInfo.status()
                    != ConnectionStatus.CONNECTED) {

                return null;
            }

            return liveLapHistoryService.getObservedLapStart(
                    generation,
                    snapshot,
                    participantId,
                    lapNumber
            );
        }
    }

    public record LiveConnectionState(

            long connectionGeneration,

            ProviderConnectionInfo connectionInfo,

            LiveRaceSnapshot snapshot

    ) {
    }

    private static ProviderConnectionInfo disconnectedInfo() {

        return new ProviderConnectionInfo(

                OperatingMode.SIMULATION,

                TimingProviderType.SIMULATION,

                ConnectionStatus.DISCONNECTED,

                null,

                null,

                "No live timing connection"
        );
    }

    private static String statusMessage(
            ConnectionStatus status) {

        return switch (status) {

            case DISCONNECTED ->
                    "Live timing disconnected";

            case CONNECTING ->
                    "Connecting to live timing provider";

            case CONNECTED ->
                    "Live timing connected";

            case RECONNECTING ->
                    "Reconnecting to live timing provider";

            case STALE ->
                    "Live timing data is outdated";

            case ERROR ->
                    "Live timing connection error";
        };
    }
}