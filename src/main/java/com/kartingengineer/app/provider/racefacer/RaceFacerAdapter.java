package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.common.*;

import io.socket.client.IO;
import io.socket.client.Socket;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

import java.io.IOException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;

import java.time.Duration;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Component
public class RaceFacerAdapter
        implements LiveTimingProvider {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    RaceFacerAdapter.class
            );

    private static final String BASE_URL =
            "https://live.racefacer.com";

    private static final String SOCKET_URL =
            "https://live.racefacer.com:3123";

    private final RaceFacerDataParser dataParser;

    private final HttpClient httpClient;

    private final Object connectionLock =
            new Object();

    private ConnectionStatus connectionStatus =
            ConnectionStatus.DISCONNECTED;

    private LiveTimingListener listener;

    private LiveRaceSnapshot latestSnapshot;

    private RaceFacerDataParser.TrackSettings trackSettings;

    private RaceFacerDataParser.InitialLiveData initialLiveData;

    private Socket socket;

    private Thread workerThread;

    private long connectionGeneration;

    private long eventCount;

    public RaceFacerAdapter(
            RaceFacerDataParser dataParser) {

        this.dataParser = dataParser;

        this.httpClient = HttpClient.newBuilder()

                .connectTimeout(Duration.ofSeconds(10))

                .followRedirects(HttpClient.Redirect.NEVER)

                .build();
    }

    @Override
    public TimingProviderType getProviderType() {

        return TimingProviderType.RACEFACER;
    }

    @Override
    public synchronized void connect(
            DetectedTimingProvider connection,
            LiveTimingListener listener) {

        Objects.requireNonNull(connection);
        Objects.requireNonNull(listener);

        if (connection.providerType()
                != TimingProviderType.RACEFACER) {

            throw new IllegalArgumentException(
                    "Invalid provider for RaceFacer adapter"
            );
        }

        String slug =
                connection.connectionIdentifier();

        if (!slug.matches("[a-zA-Z0-9_-]+")) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer track slug"
            );
        }

        disconnect();

        synchronized (connectionLock) {

            long generation =
                    ++connectionGeneration;

            this.listener = listener;

            latestSnapshot = null;

            trackSettings = null;

            initialLiveData = null;

            eventCount = 0;

            connectionStatus =
                    ConnectionStatus.CONNECTING;

            listener.onConnectionStatusChanged(
                    connectionStatus,
                    "Connecting to RaceFacer"
            );

            workerThread = Thread.ofVirtual()

                    .name("racefacer-live-timing")

                    .unstarted(() ->
                            initializeConnection(
                                    slug,
                                    generation
                            )
                    );

            workerThread.start();
        }
    }

    private void initializeConnection(
            String slug,
            long generation) {

        try {

            RaceFacerDataParser.TrackSettings settings =
                    loadSettings(slug);

            if (!isCurrentConnection(generation)) {

                return;
            }

            RaceFacerDataParser.InitialLiveData liveData =
                    loadLiveData(slug);

            synchronized (connectionLock) {

                if (generation != connectionGeneration) {

                    return;
                }

                trackSettings = settings;

                initialLiveData = liveData;
            }

            logger.info(
                    "RaceFacer HTTP initialization successful"
            );

            openSocket(
                    slug,
                    generation
            );

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            changeStatus(
                    generation,
                    ConnectionStatus.DISCONNECTED,
                    "RaceFacer connection interrupted"
            );

        } catch (IOException | RuntimeException exception) {

            logger.warn(
                    "RaceFacer initialization failed: {}",
                    exception.getClass().getSimpleName()
            );

            changeStatus(
                    generation,
                    ConnectionStatus.ERROR,
                    "RaceFacer connection failed"
            );

        } finally {

            synchronized (connectionLock) {

                if (generation == connectionGeneration) {

                    workerThread = null;
                }
            }
        }
    }

    private RaceFacerDataParser.TrackSettings loadSettings(
            String slug)
            throws IOException, InterruptedException {

        String url = BASE_URL
                + "/ajax/settings?slug="
                + encode(slug);

        String response = sendGetRequest(url);

        return dataParser.parseSettings(response);
    }

    private RaceFacerDataParser.InitialLiveData loadLiveData(
            String slug)
            throws IOException, InterruptedException {

        String url = BASE_URL
                + "/ajax/live-data?slug="
                + encode(slug);

        String response = sendGetRequest(url);

        return dataParser.parseLiveData(response);
    }

    private String sendGetRequest(String url)
            throws IOException, InterruptedException {

        HttpRequest request =
                HttpRequest.newBuilder(
                                URI.create(url)
                        )

                        .timeout(Duration.ofSeconds(15))

                        .header(
                                "Accept",
                                "application/json"
                        )

                        .GET()

                        .build();

        HttpResponse<String> response =
                httpClient.send(

                        request,

                        HttpResponse.BodyHandlers.ofString(
                                StandardCharsets.UTF_8
                        )
                );

        if (response.statusCode() != 200) {

            throw new IOException(
                    "RaceFacer HTTP request failed"
            );
        }

        String contentType =
                response.headers()

                        .firstValue("Content-Type")

                        .orElse("");

        if (!contentType.toLowerCase(Locale.ROOT)
                .contains("application/json")) {

            throw new IOException(
                    "Invalid RaceFacer response content type"
            );
        }

        return response.body();
    }

    private void openSocket(
            String slug,
            long generation) {

        IO.Options options = new IO.Options();

        options.path = "/socket.io/";

        options.reconnection = false;

        options.forceNew = true;

        options.timeout = 15_000;

        Socket newSocket = IO.socket(
                URI.create(SOCKET_URL),
                options
        );

        newSocket.on(
                Socket.EVENT_CONNECT,
                arguments -> {

                    synchronized (connectionLock) {

                        if (generation != connectionGeneration
                                || socket != newSocket) {

                            return;
                        }

                        newSocket.emit("join", slug);

                        changeStatus(
                                generation,
                                ConnectionStatus.CONNECTED,
                                "RaceFacer Socket.IO connected"
                        );

                        logger.info(
                                "RaceFacer socket connected; join event sent"
                        );
                    }
                }
        );

        newSocket.on(
                Socket.EVENT_CONNECT_ERROR,
                arguments -> {

                    changeStatus(
                            generation,
                            ConnectionStatus.ERROR,
                            "RaceFacer socket connection failed"
                    );

                    logger.warn(
                            "RaceFacer Socket.IO connection error"
                    );
                }
        );

        newSocket.on(
                Socket.EVENT_DISCONNECT,
                arguments -> {

                    changeStatus(
                            generation,
                            ConnectionStatus.DISCONNECTED,
                            "RaceFacer socket disconnected"
                    );
                }
        );

        newSocket.onAnyIncoming(arguments ->
                processIncomingEvent(
                        generation,
                        arguments
                )
        );

        synchronized (connectionLock) {

            if (generation != connectionGeneration) {

                newSocket.off();

                newSocket.offAnyIncoming();

                newSocket.disconnect();

                return;
            }

            socket = newSocket;

            newSocket.connect();
        }
    }

    private void processIncomingEvent(
            long generation,
            Object... arguments) {

        synchronized (connectionLock) {

            if (generation != connectionGeneration
                    || arguments == null
                    || arguments.length == 0) {

                return;
            }

            eventCount++;

            /*
             * Diagnostic logging only.
             *
             * The RaceFacer participant schema has not
             * yet been verified during an active race.
             */

            if (eventCount > 20
                    && eventCount % 100 != 0) {

                return;
            }

            String eventName =
                    String.valueOf(arguments[0])

                            .replaceAll(
                                    "[^a-zA-Z0-9_.-]",
                                    "_"
                            );

            if (eventName.length() > 80) {

                eventName = eventName.substring(0, 80);
            }

            logger.info(
                    "RaceFacer event #{}: name={}, arguments={}",
                    eventCount,
                    eventName,
                    arguments.length - 1
            );

            for (int i = 1; i < arguments.length; i++) {

                Object argument = arguments[i];

                logger.info(
                        "RaceFacer argument {} type: {}",
                        i,
                        argument == null

                                ? "null"

                                : argument.getClass()
                                .getSimpleName()
                );
            }
        }
    }

    private boolean isCurrentConnection(
            long generation) {

        synchronized (connectionLock) {

            return generation == connectionGeneration;
        }
    }

    private void changeStatus(
            long generation,
            ConnectionStatus status,
            String message) {

        synchronized (connectionLock) {

            if (generation != connectionGeneration) {

                return;
            }

            connectionStatus = status;

            if (listener != null) {

                listener.onConnectionStatusChanged(
                        status,
                        message
                );
            }
        }
    }

    @Override
    public synchronized void disconnect() {

        Socket previousSocket;

        Thread previousThread;

        synchronized (connectionLock) {

            ++connectionGeneration;

            previousSocket = socket;

            previousThread = workerThread;

            socket = null;

            workerThread = null;

            latestSnapshot = null;

            trackSettings = null;

            initialLiveData = null;

            eventCount = 0;

            connectionStatus =
                    ConnectionStatus.DISCONNECTED;

            if (listener != null) {

                listener.onConnectionStatusChanged(
                        connectionStatus,
                        "RaceFacer disconnected"
                );
            }

            listener = null;
        }

        if (previousThread != null) {

            previousThread.interrupt();
        }

        if (previousSocket != null) {

            previousSocket.offAnyIncoming();

            previousSocket.off();

            previousSocket.disconnect();
        }
    }

    @Override
    public ConnectionStatus getConnectionStatus() {

        synchronized (connectionLock) {

            return connectionStatus;
        }
    }

    @Override
    public Optional<LiveRaceSnapshot> getLatestSnapshot() {

        synchronized (connectionLock) {

            return Optional.ofNullable(latestSnapshot);
        }
    }

    public Optional<RaceFacerDataParser.TrackSettings>
    getTrackSettings() {

        synchronized (connectionLock) {

            return Optional.ofNullable(trackSettings);
        }
    }

    public Optional<RaceFacerDataParser.InitialLiveData>
    getInitialLiveData() {

        synchronized (connectionLock) {

            return Optional.ofNullable(initialLiveData);
        }
    }

    @PreDestroy
    @Override
    public void close() {

        disconnect();
    }

    private String encode(String value) {

        return URLEncoder.encode(
                value,
                StandardCharsets.UTF_8
        );
    }
}