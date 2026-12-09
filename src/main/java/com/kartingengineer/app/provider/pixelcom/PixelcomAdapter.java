package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.common.*;

import jakarta.annotation.PreDestroy;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;

import java.time.Duration;

import java.util.Objects;
import java.util.Optional;

@Component
public class PixelcomAdapter
        implements LiveTimingProvider {

    private static final String BASE_URL =
            "https://livetiming.pixelcom.io";

    private static final int MAX_EVENT_LENGTH =
            2_000_000;

    private final JsonMapper jsonMapper;

    private final PixelcomDataParser dataParser;

    private final HttpClient httpClient;

    private final Object connectionLock =
            new Object();

    private ConnectionStatus connectionStatus =
            ConnectionStatus.DISCONNECTED;

    private LiveRaceSnapshot latestSnapshot;

    private LiveTimingListener listener;

    private Thread workerThread;

    private InputStream activeStream;

    private long connectionGeneration;

    public PixelcomAdapter(
            JsonMapper jsonMapper,
            PixelcomDataParser dataParser) {

        this.jsonMapper = jsonMapper;

        this.dataParser = dataParser;

        this.httpClient = HttpClient.newBuilder()

                .connectTimeout(Duration.ofSeconds(10))

                .followRedirects(HttpClient.Redirect.NEVER)

                .build();
    }

    @Override
    public TimingProviderType getProviderType() {

        return TimingProviderType.PIXELCOM;
    }

    @Override
    public synchronized void connect(
            DetectedTimingProvider connection,
            LiveTimingListener listener) {

        Objects.requireNonNull(connection);
        Objects.requireNonNull(listener);

        if (connection.providerType()
                != TimingProviderType.PIXELCOM) {

            throw new IllegalArgumentException(
                    "Invalid provider for Pixelcom adapter"
            );
        }

        String token =
                connection.connectionIdentifier();

        if (!token.matches("[a-zA-Z0-9_-]{1,512}")) {

            throw new IllegalArgumentException(
                    "Invalid Pixelcom token"
            );
        }

        disconnect();

        synchronized (connectionLock) {

            long generation =
                    ++connectionGeneration;

            this.listener = listener;

            latestSnapshot = null;

            connectionStatus =
                    ConnectionStatus.CONNECTING;

            listener.onConnectionStatusChanged(
                    connectionStatus,
                    "Connecting to Pixelcom"
            );

            workerThread = Thread.ofVirtual()

                    .name("pixelcom-live-timing")

                    .unstarted(() ->
                            runConnection(
                                    token,
                                    generation
                            )
                    );

            workerThread.start();
        }
    }

    private void runConnection(
            String token,
            long generation) {

        try {

            String channel = resolveToken(token);

            if (!isCurrentConnection(generation)) {

                return;
            }

            openStream(
                    token,
                    channel,
                    generation
            );

            changeStatus(
                    generation,
                    ConnectionStatus.DISCONNECTED,
                    "Pixelcom stream closed"
            );

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            changeStatus(
                    generation,
                    ConnectionStatus.DISCONNECTED,
                    "Pixelcom connection interrupted"
            );

        } catch (IOException | RuntimeException exception) {

            changeStatus(
                    generation,
                    ConnectionStatus.ERROR,
                    "Pixelcom connection failed"
            );

        } finally {

            synchronized (connectionLock) {

                if (generation == connectionGeneration) {

                    workerThread = null;

                    activeStream = null;
                }
            }
        }
    }

    private String resolveToken(String token)
            throws IOException, InterruptedException {

        URI uri = URI.create(

                BASE_URL

                        + "/api/resolve-token?token="

                        + encode(token)
        );

        HttpRequest request =
                HttpRequest.newBuilder(uri)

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
                    "Pixelcom token resolution failed"
            );
        }

        JsonNode root =
                jsonMapper.readTree(response.body());

        if (root == null || !root.isObject()) {

            throw new IOException(
                    "Invalid Pixelcom token response"
            );
        }

        boolean deactivated =
                root.path("isDeactivated")
                        .asBoolean(false);

        boolean notRegistered =
                root.path("isNotRegistered")
                        .asBoolean(false);

        if (deactivated || notRegistered) {

            throw new IOException(
                    "Pixelcom token is not active"
            );
        }

        String channel =
                root.path("channel").asText("");

        if (channel.isBlank() || channel.length() > 512) {

            throw new IOException(
                    "Pixelcom channel is missing or invalid"
            );
        }

        return channel;
    }

    private void openStream(
            String token,
            String channel,
            long generation)
            throws IOException, InterruptedException {

        URI streamUri = URI.create(

                BASE_URL

                        + "/stream?channel="

                        + encode(channel)

                        + "&subscribeKey="

                        + encode(channel)

                        + "&token="

                        + encode(token)
        );

        HttpRequest request =
                HttpRequest.newBuilder(streamUri)

                        .timeout(Duration.ofSeconds(20))

                        .header(
                                "Accept",
                                "text/event-stream"
                        )

                        .header(
                                "Cache-Control",
                                "no-cache"
                        )

                        .GET()

                        .build();

        HttpResponse<InputStream> response =
                httpClient.send(

                        request,

                        HttpResponse.BodyHandlers.ofInputStream()
                );

        try (InputStream stream = response.body()) {

            if (response.statusCode() != 200) {

                throw new IOException(
                        "Pixelcom stream request failed"
                );
            }

            String contentType =
                    response.headers()

                            .firstValue("Content-Type")

                            .orElse("");

            if (!contentType.toLowerCase(
                    java.util.Locale.ROOT
            ).startsWith("text/event-stream")) {

                throw new IOException(
                        "Invalid Pixelcom stream content type"
                );
            }

            synchronized (connectionLock) {

                if (generation != connectionGeneration) {

                    return;
                }

                activeStream = stream;
            }

            changeStatus(
                    generation,
                    ConnectionStatus.CONNECTED,
                    "Pixelcom stream connected"
            );

            readStream(
                    stream,
                    generation
            );
        }
    }

    private void readStream(
            InputStream stream,
            long generation)
            throws IOException {

        try (BufferedReader reader =
                     new BufferedReader(
                             new InputStreamReader(
                                     stream,
                                     StandardCharsets.UTF_8
                             )
                     )) {

            StringBuilder eventData =
                    new StringBuilder();

            String line;

            boolean firstLine = true;

            while (isCurrentConnection(generation)
                    && !Thread.currentThread().isInterrupted()
                    && (line = reader.readLine()) != null) {

                if (firstLine) {

                    firstLine = false;

                    if (line.startsWith("\uFEFF")) {

                        line = line.substring(1);
                    }
                }

                if (line.isEmpty()) {

                    if (!eventData.isEmpty()) {

                        processEvent(
                                eventData.toString(),
                                generation
                        );

                        eventData.setLength(0);
                    }

                    continue;
                }

                if (line.equals("data")
                        || line.startsWith("data:")) {

                    String data = line.equals("data")

                            ? ""

                            : line.substring(5);

                    if (data.startsWith(" ")) {

                        data = data.substring(1);
                    }

                    if (data.length()
                            > MAX_EVENT_LENGTH
                            - eventData.length() - 1) {

                        throw new IOException(
                                "Pixelcom event is too large"
                        );
                    }

                    if (!eventData.isEmpty()) {

                        eventData.append('\n');
                    }

                    eventData.append(data);
                }
            }
        }
    }

    private void processEvent(
            String json,
            long generation) {

        Optional<LiveRaceSnapshot> parsedSnapshot;

        try {

            parsedSnapshot =
                    dataParser.parse(json);

        } catch (RuntimeException exception) {

            // Ignore malformed events without exposing
            // provider payloads or connection tokens.

            return;
        }

        if (parsedSnapshot.isEmpty()) {

            return;
        }

        LiveRaceSnapshot snapshot =
                parsedSnapshot.get();

        synchronized (connectionLock) {

            if (generation != connectionGeneration) {

                return;
            }

            latestSnapshot = snapshot;

            if (listener != null) {

                listener.onSnapshot(snapshot);
            }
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

    private boolean isCurrentConnection(
            long generation) {

        synchronized (connectionLock) {

            return generation == connectionGeneration;
        }
    }

    @Override
    public synchronized void disconnect() {

        Thread previousThread;

        InputStream previousStream;

        synchronized (connectionLock) {

            ++connectionGeneration;

            previousThread = workerThread;

            previousStream = activeStream;

            workerThread = null;

            activeStream = null;

            latestSnapshot = null;

            connectionStatus =
                    ConnectionStatus.DISCONNECTED;

            if (listener != null) {

                listener.onConnectionStatusChanged(
                        connectionStatus,
                        "Pixelcom disconnected"
                );
            }

            listener = null;
        }

        if (previousThread != null) {

            previousThread.interrupt();
        }

        if (previousStream != null) {

            try {

                previousStream.close();

            } catch (IOException ignored) {

            }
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