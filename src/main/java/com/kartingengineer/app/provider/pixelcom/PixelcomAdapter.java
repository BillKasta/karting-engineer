package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.common.*;

import jakarta.annotation.PreDestroy;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
import java.time.Instant;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Component
public class PixelcomAdapter implements LiveTimingProvider {

    private static final Logger log =
            LoggerFactory.getLogger(PixelcomAdapter.class);

    private static final String BASE_URL =
            "https://livetiming.pixelcom.io";

    private static final int MAX_EVENT_LENGTH =
            2_000_000;

    private final JsonMapper jsonMapper;

    private final PixelcomDataParser dataParser;

    private final HttpClient httpClient;

    private final PixelcomHeartbeatMonitor heartbeatMonitor =
            new PixelcomHeartbeatMonitor();

    private final PixelcomSessionTracker sessionTracker =
            new PixelcomSessionTracker();

    private final Object connectionLock =
            new Object();

    private ConnectionStatus connectionStatus =
            ConnectionStatus.DISCONNECTED;

    private LiveRaceSnapshot latestSnapshot;

    private LiveTimingListener listener;

    private Thread workerThread;

    private InputStream activeStream;

    private long connectionGeneration;

    private int reconnectAttempt;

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

        if (token == null
                || !token.matches("[a-zA-Z0-9_-]{1,512}")) {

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

            reconnectAttempt = 0;

            heartbeatMonitor.reset();

            sessionTracker.reset();

            connectionStatus =
                    ConnectionStatus.CONNECTING;

            listener.onConnectionStatusChanged(
                    connectionStatus,
                    "Connecting to Pixelcom"
            );

            log.info(
                    "Pixelcom connecting (generation={})",
                    generation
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

    // ==================================================
    // CONNECTION AND AUTOMATIC RECONNECTION
    // ==================================================

    private void runConnection(
            String token,
            long generation) {

        try {

            while (isCurrentConnection(generation)) {

                try {

                    log.info(
                            "Pixelcom resolving token (generation={})",
                            generation
                    );

                    String channel = resolveToken(token);

                    if (!isCurrentConnection(generation)) {

                        return;
                    }

                    log.info(
                            "Pixelcom token resolved (generation={})",
                            generation
                    );

                    openStream(
                            token,
                            channel,
                            generation
                    );

                    log.info(
                            "Pixelcom SSE ended (generation={})",
                            generation
                    );

                } catch (InterruptedException exception) {

                    if (!isCurrentConnection(generation)) {

                        Thread.currentThread().interrupt();

                        return;
                    }

                    log.warn(
                            "Pixelcom connection interrupted"
                    );

                } catch (IOException | RuntimeException exception) {

                    log.warn(
                            "Pixelcom stream failed: {} (generation={})",
                            exception.getClass().getSimpleName(),
                            generation
                    );

                } finally {

                    synchronized (connectionLock) {

                        if (generation == connectionGeneration) {

                            activeStream = null;

                            heartbeatMonitor.reset();

                            changeStatus(
                                    generation,
                                    ConnectionStatus.RECONNECTING,
                                    "Pixelcom connection interrupted"
                            );
                        }
                    }
                }

                if (!isCurrentConnection(generation)) {

                    return;
                }

                Thread.interrupted();

                if (!waitBeforeReconnect(generation)) {

                    return;
                }
            }

        } finally {

            synchronized (connectionLock) {

                if (generation == connectionGeneration) {

                    workerThread = null;

                    activeStream = null;

                    heartbeatMonitor.reset();
                }
            }

            log.info(
                    "Pixelcom worker finished (generation={})",
                    generation
            );
        }
    }

    private boolean waitBeforeReconnect(long generation) {

        Duration delay;

        int attempt;

        synchronized (connectionLock) {

            if (generation != connectionGeneration) {

                return false;
            }

            if (reconnectAttempt < Integer.MAX_VALUE) {

                reconnectAttempt++;
            }

            attempt = reconnectAttempt;

            delay = PixelcomReconnectPolicy.getDelay(
                    attempt
            );

            changeStatus(
                    generation,
                    ConnectionStatus.RECONNECTING,
                    "Reconnecting to Pixelcom"
            );
        }

        log.info(
                "Pixelcom reconnect attempt {} scheduled in {} seconds",
                attempt,
                delay.toSeconds()
        );

        try {

            Thread.sleep(delay.toMillis());

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            return false;
        }

        if (!isCurrentConnection(generation)) {

            return false;
        }

        log.info(
                "Pixelcom reconnect attempt {} started",
                attempt
        );

        return true;
    }

    // ==================================================
    // TOKEN RESOLUTION
    // ==================================================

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

        log.info(
                "Pixelcom token HTTP status: {}",
                response.statusCode()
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

        if (channel.isBlank()
                || channel.length() > 512) {

            throw new IOException(
                    "Pixelcom channel is missing or invalid"
            );
        }

        return channel;
    }

    // ==================================================
    // SSE CONNECTION
    // ==================================================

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

        log.info(
                "Opening Pixelcom SSE (generation={})",
                generation
        );

        HttpResponse<InputStream> response =
                httpClient.send(
                        request,
                        HttpResponse.BodyHandlers.ofInputStream()
                );

        try (InputStream stream = response.body()) {

            log.info(
                    "Pixelcom SSE HTTP status: {}",
                    response.statusCode()
            );

            if (response.statusCode() != 200) {

                throw new IOException(
                        "Pixelcom stream request failed"
                );
            }

            String contentType =
                    response.headers()
                            .firstValue("Content-Type")
                            .orElse("");

            if (!contentType.toLowerCase(Locale.ROOT)
                    .startsWith("text/event-stream")) {

                throw new IOException(
                        "Invalid Pixelcom stream content type"
                );
            }

            synchronized (connectionLock) {

                if (generation != connectionGeneration) {

                    return;
                }

                activeStream = stream;

                heartbeatMonitor.start(
                        Instant.now()
                );

                if (reconnectAttempt > 0) {

                    log.info(
                            "Pixelcom SSE connection restored"
                    );
                }

                if (latestSnapshot == null) {

                    changeStatus(
                            generation,
                            ConnectionStatus.CONNECTED,
                            "Pixelcom stream connected"
                    );

                } else {

                    changeStatus(
                            generation,
                            ConnectionStatus.RECONNECTING,
                            "Waiting for new Pixelcom race data"
                    );

                    log.info(
                            "Pixelcom waiting for fresh race data"
                    );
                }
            }

            log.info(
                    "Pixelcom heartbeat monitoring started"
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

            long linesRead = 0;

            long eventsRead = 0;

            long heartbeatsRead = 0;

            log.info(
                    "Pixelcom SSE reader started (generation={})",
                    generation
            );

            while (isCurrentConnection(generation)

                    && !Thread.currentThread().isInterrupted()

                    && (line = reader.readLine()) != null) {

                if (firstLine) {

                    firstLine = false;

                    if (line.startsWith("\uFEFF")) {

                        line = line.substring(1);
                    }
                }

                Instant receivedAt =
                        Instant.now();

                synchronized (connectionLock) {

                    if (generation != connectionGeneration
                            || activeStream != stream) {

                        return;
                    }

                    heartbeatMonitor.recordActivity(
                            receivedAt
                    );

                    if (line.startsWith(":")) {

                        heartbeatMonitor.recordHeartbeat(
                                receivedAt
                        );
                    }

                    Instant connectedAt =
                            heartbeatMonitor.getConnectedAt();

                    if (connectedAt != null
                            && Duration.between(
                            connectedAt,
                            receivedAt
                    ).compareTo(Duration.ofSeconds(65)) >= 0) {

                        reconnectAttempt = 0;
                    }
                }

                linesRead++;

                if (line.startsWith(":")) {

                    heartbeatsRead++;

                    log.info(
                            "Pixelcom heartbeat received: count={}, at={}",
                            heartbeatsRead,
                            receivedAt
                    );

                    continue;
                }

                if (line.isEmpty()) {

                    if (!eventData.isEmpty()) {

                        eventsRead++;

                        log.info(
                                "Pixelcom SSE event #{}",
                                eventsRead
                        );

                        processEvent(
                                eventData.toString(),
                                generation,
                                stream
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

            log.info(
                    "Pixelcom SSE reader ended: lines={}, events={}, heartbeats={}",
                    linesRead,
                    eventsRead,
                    heartbeatsRead
            );
        }
    }

    // ==================================================
    // RACE DATA AND SESSION TRACKING
    // ==================================================

    private void processEvent(
            String json,
            long generation,
            InputStream stream) {

        Optional<LiveRaceSnapshot> parsedSnapshot;

        String header = "unknown";

        int driverCount = -1;

        try {

            JsonNode root =
                    jsonMapper.readTree(json);

            if (root != null && root.isObject()) {

                String candidate =
                        root.path("Header").asText("");

                if (candidate.matches(
                        "[a-zA-Z0-9_-]{1,64}"
                )) {

                    header = candidate;
                }

                JsonNode drivers =
                        root.path("DriverList");

                if (drivers.isArray()) {

                    driverCount = drivers.size();
                }
            }

            log.info(
                    "Pixelcom SSE event: header={}, driverCount={}, chars={}",
                    header,
                    driverCount,
                    json.length()
            );

            parsedSnapshot =
                    dataParser.parse(json);

        } catch (RuntimeException exception) {

            log.warn(
                    "Pixelcom parse failed: header={}, error={}",
                    header,
                    exception.getClass().getSimpleName()
            );

            return;
        }

        if (parsedSnapshot.isEmpty()) {

            log.info(
                    "Pixelcom event ignored: header={}",
                    header
            );

            return;
        }

        synchronized (connectionLock) {

            if (generation != connectionGeneration
                    || activeStream != stream) {

                return;
            }

            String previousSessionId =
                    sessionTracker.getSessionId();

            Optional<LiveRaceSnapshot> trackedSnapshot =
                    sessionTracker.accept(
                            parsedSnapshot.get()
                    );

            if (trackedSnapshot.isEmpty()) {

                changeStatus(
                        generation,
                        ConnectionStatus.STALE,
                        "Pixelcom session identity is uncertain"
                );

                log.warn(
                        "Pixelcom snapshot withheld: session uncertain"
                );

                return;
            }

            LiveRaceSnapshot snapshot =
                    trackedSnapshot.get();

            String currentSessionId =
                    snapshot.sessionId();

            if (previousSessionId == null) {

                log.info(
                        "Pixelcom initial session created: {}",
                        currentSessionId
                );

            } else if (!Objects.equals(
                    previousSessionId,
                    currentSessionId
            )) {

                // Block race commands until the new
                // session snapshot has been published.

                changeStatus(
                        generation,
                        ConnectionStatus.STALE,
                        "Pixelcom session changed"
                );

                log.info(
                        "Pixelcom new session detected: previous={}, current={}",
                        previousSessionId,
                        currentSessionId
                );
            }

            latestSnapshot = snapshot;

            heartbeatMonitor.recordRaceData(
                    Instant.now()
            );

            reconnectAttempt = 0;

            if (listener != null) {

                listener.onSnapshot(snapshot);
            }

            if (connectionStatus
                    != ConnectionStatus.CONNECTED) {

                changeStatus(
                        generation,
                        ConnectionStatus.CONNECTED,
                        "Pixelcom race data available"
                );

                log.info(
                        "Pixelcom race data restored: session={}",
                        currentSessionId
                );
            }

            log.info(
                    "Pixelcom snapshot published: session={}, participants={}, elapsed={}, remaining={}, receivedAt={}",
                    currentSessionId,
                    snapshot.entries().size(),
                    snapshot.elapsedTimeMillis(),
                    snapshot.remainingTimeMillis(),
                    snapshot.receivedAt()
            );
        }
    }

    // ==================================================
    // HEARTBEAT MONITORING
    // ==================================================

    @Scheduled(fixedDelay = 5000)
    public void checkHeartbeat() {

        InputStream timedOutStream;

        synchronized (connectionLock) {

            if (activeStream == null) {

                return;
            }

            if (connectionStatus != ConnectionStatus.CONNECTED

                    && connectionStatus
                    != ConnectionStatus.RECONNECTING

                    && connectionStatus
                    != ConnectionStatus.STALE) {

                return;
            }

            Instant now =
                    Instant.now();

            if (!heartbeatMonitor.isTimedOut(now)) {

                return;
            }

            log.warn(
                    "Pixelcom heartbeat timeout: lastActivity={}, lastHeartbeat={}, lastRaceData={}",
                    heartbeatMonitor.getLastActivityAt(),
                    heartbeatMonitor.getLastHeartbeatAt(),
                    heartbeatMonitor.getLastRaceDataAt()
            );

            timedOutStream = activeStream;

            activeStream = null;

            heartbeatMonitor.reset();

            changeStatus(
                    connectionGeneration,
                    ConnectionStatus.RECONNECTING,
                    "Pixelcom heartbeat timeout"
            );

            if (workerThread != null) {

                workerThread.interrupt();
            }
        }

        closeStream(timedOutStream);
    }

    // ==================================================
    // CONNECTION MANAGEMENT
    // ==================================================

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

            reconnectAttempt = 0;

            heartbeatMonitor.reset();

            sessionTracker.reset();

            connectionStatus =
                    ConnectionStatus.DISCONNECTED;

            if (listener != null) {

                listener.onConnectionStatusChanged(
                        connectionStatus,
                        "Pixelcom disconnected"
                );
            }

            listener = null;

            if (previousThread != null) {

                previousThread.interrupt();
            }
        }

        closeStream(previousStream);

        log.info("Pixelcom disconnected");
    }

    private void closeStream(InputStream stream) {

        if (stream == null) {

            return;
        }

        try {

            stream.close();

        } catch (IOException ignored) {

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