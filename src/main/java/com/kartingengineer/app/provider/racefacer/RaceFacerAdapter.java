package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.common.*;

import io.socket.client.IO;
import io.socket.client.Socket;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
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

import static com.kartingengineer.app.provider.racefacer
        .RaceFacerTimestampValidator.ValidationResult;

@Component
public class RaceFacerAdapter implements LiveTimingProvider {

    private static final Logger logger =
            LoggerFactory.getLogger(RaceFacerAdapter.class);

    private static final String BASE_URL =
            "https://live.racefacer.com";

    private static final String SOCKET_URL =
            "https://live.racefacer.com:3123";

    private static final int MAX_EVENT_LENGTH = 2_000_000;

    private final RaceFacerDataParser dataParser;

    private final HttpClient httpClient;

    private final RaceFacerTimestampValidator timestampValidator =
            new RaceFacerTimestampValidator();

    private final RaceFacerConnectionMonitor connectionMonitor =
            new RaceFacerConnectionMonitor();

    private final RaceFacerSessionTracker sessionTracker =
            new RaceFacerSessionTracker();

    private final Object connectionLock = new Object();

    private ConnectionStatus connectionStatus =
            ConnectionStatus.DISCONNECTED;

    private LiveTimingListener listener;

    private LiveRaceSnapshot latestSnapshot;

    private PendingSnapshot initialSnapshot;

    private RaceFacerDataParser.TrackSettings trackSettings;

    private RaceFacerDataParser.InitialLiveData initialLiveData;

    private Socket socket;

    private Thread workerThread;

    private String currentSlug;

    private boolean connectionRequested;

    private long connectionGeneration;

    private long connectionAttemptId;

    private int reconnectAttempt;

    private Instant nextReconnectAt;

    private long eventCount;

    private long snapshotCount;

    private long rejectedSnapshotCount;

    private long duplicateSnapshotCount;

    public RaceFacerAdapter(RaceFacerDataParser dataParser) {

        this.dataParser = dataParser;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    // ==================================================
    // PROVIDER TYPE
    // ==================================================

    @Override
    public TimingProviderType getProviderType() {

        return TimingProviderType.RACEFACER;
    }

    // ==================================================
    // MANUAL CONNECTION
    // ==================================================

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

        String slug = connection.connectionIdentifier();

        if (slug == null
                || !slug.matches("[a-zA-Z0-9_-]{1,512}")) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer track slug"
            );
        }

        disconnect();

        synchronized (connectionLock) {

            ++connectionGeneration;

            this.listener = listener;

            currentSlug = slug;

            connectionRequested = true;

            latestSnapshot = null;

            initialSnapshot = null;

            trackSettings = null;

            initialLiveData = null;

            eventCount = 0;

            snapshotCount = 0;

            rejectedSnapshotCount = 0;

            duplicateSnapshotCount = 0;

            reconnectAttempt = 0;

            nextReconnectAt = null;

            timestampValidator.reset();

            connectionMonitor.reset();

            sessionTracker.reset();

            changeStatus(
                    connectionGeneration,
                    ConnectionStatus.CONNECTING,
                    "Connecting to RaceFacer"
            );

            startConnectionAttempt(connectionGeneration);
        }
    }

    // ==================================================
    // START CONNECTION ATTEMPT
    // ==================================================

    private void startConnectionAttempt(long generation) {

        synchronized (connectionLock) {

            if (!connectionRequested
                    || generation != connectionGeneration
                    || currentSlug == null
                    || workerThread != null
                    || socket != null) {

                return;
            }

            long attemptId = ++connectionAttemptId;

            String slug = currentSlug;

            nextReconnectAt = null;

            initialSnapshot = null;

            connectionMonitor.startConnection(Instant.now());

            logger.info(
                    "RaceFacer connection attempt started: generation={}, attemptId={}, reconnectAttempt={}",
                    generation,
                    attemptId,
                    reconnectAttempt
            );

            workerThread = Thread.ofVirtual()
                    .name("racefacer-connection-" + attemptId)
                    .unstarted(() ->
                            initializeConnection(
                                    slug,
                                    generation,
                                    attemptId
                            )
                    );

            workerThread.start();
        }
    }

    // ==================================================
    // HTTP INITIALIZATION
    // ==================================================

    private void initializeConnection(
            String slug,
            long generation,
            long attemptId) {

        try {

            RaceFacerDataParser.TrackSettings settings =
                    loadSettings(slug);

            if (!isCurrentAttempt(generation, attemptId)) {

                return;
            }

            String liveDataJson = loadLiveData(slug);

            Instant receivedAt = Instant.now();

            RaceFacerDataParser.InitialLiveData liveData =
                    dataParser.parseLiveData(liveDataJson);

            Optional<PendingSnapshot> parsedSnapshot =
                    prepareSnapshot(liveDataJson, receivedAt);

            synchronized (connectionLock) {

                if (!isCurrentAttempt(generation, attemptId)) {

                    return;
                }

                trackSettings = settings;

                initialLiveData = liveData;

                initialSnapshot = parsedSnapshot.orElse(null);
            }

            logger.info(
                    "RaceFacer HTTP initialization successful"
            );

            logger.info(
                    "RaceFacer track: {}",
                    settings.trackName()
            );

            if (parsedSnapshot.isPresent()) {

                PendingSnapshot pending = parsedSnapshot.get();

                logger.info(
                        "RaceFacer initial snapshot: session={}, participants={}, dataTimestamp={}, socketTimestamp={}",
                        pending.snapshot().sessionName(),
                        pending.snapshot().entries().size(),
                        pending.dataTimestamp(),
                        pending.socketTimestamp()
                );

            } else {

                logger.info(
                        "RaceFacer initial data contains no participants"
                );
            }

            openSocket(slug, generation, attemptId);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            scheduleReconnect(
                    generation,
                    attemptId,
                    "RaceFacer connection interrupted"
            );

        } catch (IOException | RuntimeException exception) {

            logger.warn(
                    "RaceFacer initialization failed: {}",
                    exception.getClass().getSimpleName()
            );

            scheduleReconnect(
                    generation,
                    attemptId,
                    "RaceFacer initialization failed"
            );

        } finally {

            synchronized (connectionLock) {

                if (generation == connectionGeneration
                        && attemptId == connectionAttemptId
                        && workerThread == Thread.currentThread()) {

                    workerThread = null;
                }
            }
        }
    }

    // ==================================================
    // LOAD TRACK SETTINGS
    // ==================================================

    private RaceFacerDataParser.TrackSettings loadSettings(
            String slug)
            throws IOException, InterruptedException {

        String url = BASE_URL
                + "/ajax/settings?slug="
                + encode(slug);

        String response = sendGetRequest(url);

        return dataParser.parseSettings(response);
    }

    // ==================================================
    // LOAD INITIAL LIVE DATA
    // ==================================================

    private String loadLiveData(String slug)
            throws IOException, InterruptedException {

        String url = BASE_URL
                + "/ajax/live-data?slug="
                + encode(slug);

        return sendGetRequest(url);
    }

    // ==================================================
    // HTTP REQUEST
    // ==================================================

    private String sendGetRequest(String url)
            throws IOException, InterruptedException {

        HttpRequest request =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(15))
                        .header("Accept", "application/json")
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

        String body = response.body();

        if (body == null
                || body.length() > MAX_EVENT_LENGTH) {

            throw new IOException(
                    "Invalid RaceFacer response size"
            );
        }

        return body;
    }

    // ==================================================
    // SOCKET.IO CONNECTION
    // ==================================================

    private void openSocket(
            String slug,
            long generation,
            long attemptId) {

        IO.Options options = new IO.Options();

        options.path = "/socket.io/";

        /*
         * Reconnection is managed by this adapter.
         *
         * Do not enable a second independent
         * reconnection mechanism inside Socket.IO.
         */

        options.reconnection = false;

        options.forceNew = true;

        options.timeout = 15_000;

        Socket newSocket = IO.socket(
                URI.create(SOCKET_URL),
                options
        );

        // ==============================================
        // CONNECT EVENT
        // ==============================================

        newSocket.on(
                Socket.EVENT_CONNECT,
                arguments -> {

                    synchronized (connectionLock) {

                        if (!isCurrentSocket(
                                generation,
                                attemptId,
                                newSocket
                        )) {

                            return;
                        }

                        connectionMonitor.recordConnected(
                                Instant.now()
                        );

                        if (!connectionMonitor.isConnected()) {
                            return;
                        }

                        boolean reconnecting =
                                reconnectAttempt > 0;

                        newSocket.emit("join", slug);

                        logger.info(
                                "RaceFacer socket connected; join event sent"
                        );

                        if (reconnecting) {

                            logger.info(
                                    "RaceFacer socket restored after reconnect attempt {}",
                                    reconnectAttempt
                            );
                        }

                        /*
                         * Socket connectivity alone does not
                         * prove that race data is reliable.
                         */

                        if (reconnecting
                                || latestSnapshot != null) {

                            changeStatus(
                                    generation,
                                    ConnectionStatus.STALE,
                                    "RaceFacer socket restored; waiting for fresh race data"
                            );
                        }

                        /*
                         * Transport reconnection succeeded.
                         * Future transport failures start
                         * with the first retry delay.
                         */

                        reconnectAttempt = 0;

                        nextReconnectAt = null;

                        if (initialSnapshot != null) {

                            PendingSnapshot pending =
                                    initialSnapshot;

                            initialSnapshot = null;

                            processPreparedSnapshot(
                                    generation,
                                    newSocket,
                                    pending
                            );

                        } else if (!reconnecting
                                && latestSnapshot == null) {

                            changeStatus(
                                    generation,
                                    ConnectionStatus.CONNECTED,
                                    "RaceFacer connected; waiting for race data"
                            );
                        }
                    }
                }
        );

        // ==============================================
        // CONNECTION ERROR
        // ==============================================

        newSocket.on(
                Socket.EVENT_CONNECT_ERROR,
                arguments -> {

                    synchronized (connectionLock) {

                        if (!isCurrentSocket(
                                generation,
                                attemptId,
                                newSocket
                        )) {

                            return;
                        }

                        logger.warn(
                                "RaceFacer Socket.IO connection error"
                        );

                        scheduleReconnect(
                                generation,
                                attemptId,
                                "RaceFacer socket connection failed"
                        );
                    }
                }
        );

        // ==============================================
        // DISCONNECT EVENT
        // ==============================================

        newSocket.on(
                Socket.EVENT_DISCONNECT,
                arguments -> {

                    synchronized (connectionLock) {

                        if (!isCurrentSocket(
                                generation,
                                attemptId,
                                newSocket
                        )) {

                            return;
                        }

                        logger.warn(
                                "RaceFacer Socket.IO disconnected"
                        );

                        scheduleReconnect(
                                generation,
                                attemptId,
                                "RaceFacer socket disconnected"
                        );
                    }
                }
        );

        // ==============================================
        // INCOMING EVENTS
        // ==============================================

        newSocket.onAnyIncoming(arguments ->
                processIncomingEvent(
                        slug,
                        generation,
                        newSocket,
                        arguments
                )
        );

        synchronized (connectionLock) {

            if (!isCurrentAttempt(generation, attemptId)) {

                closeSocket(newSocket);

                return;
            }

            socket = newSocket;

            newSocket.connect();
        }
    }

    // ==================================================
    // SCHEDULE AUTOMATIC RECONNECTION
    // ==================================================

    private void scheduleReconnect(
            long generation,
            long attemptId,
            String reason) {

        synchronized (connectionLock) {

            if (!isCurrentAttempt(generation, attemptId)) {

                return;
            }

            connectionMonitor.recordDisconnected(
                    Instant.now()
            );

            /*
             * Invalidate callbacks and HTTP results
             * from the failed attempt.
             *
             * The main connection generation remains
             * unchanged during automatic reconnection.
             */

            ++connectionAttemptId;

            Socket previousSocket = socket;

            Thread previousThread = workerThread;

            socket = null;

            workerThread = null;

            initialSnapshot = null;

            if (reconnectAttempt < Integer.MAX_VALUE) {

                reconnectAttempt++;
            }

            Duration delay =
                    RaceFacerReconnectPolicy.getDelay(
                            reconnectAttempt
                    );

            nextReconnectAt = Instant.now().plus(delay);

            changeStatus(
                    generation,
                    ConnectionStatus.RECONNECTING,
                    reason + "; retry in "
                            + delay.toSeconds()
                            + " seconds"
            );

            logger.warn(
                    "RaceFacer reconnect scheduled: attempt={}, delaySeconds={}, reason={}",
                    reconnectAttempt,
                    delay.toSeconds(),
                    reason
            );

            if (previousThread != null
                    && previousThread != Thread.currentThread()) {

                previousThread.interrupt();
            }

            closeSocket(previousSocket);

            /*
             * Intentionally preserve:
             *
             * latestSnapshot
             * timestampValidator
             * sessionTracker
             * connectionGeneration
             * trackSettings
             * connection listener
             * race-related application state
             */
        }
    }

    // ==================================================
    // CONNECTION TIMEOUT AND RETRY MONITOR
    // ==================================================

    @Scheduled(fixedDelay = 1000)
    public void monitorDataFreshness() {

        synchronized (connectionLock) {

            if (!connectionRequested) {

                return;
            }

            Instant now = Instant.now();

            if (connectionMonitor.hasConnectionTimedOut(now)) {

                logger.warn(
                        "RaceFacer connection attempt timed out"
                );

                scheduleReconnect(
                        connectionGeneration,
                        connectionAttemptId,
                        "RaceFacer connection attempt timed out"
                );

                return;
            }

            if (nextReconnectAt != null
                    && !now.isBefore(nextReconnectAt)) {

                startConnectionAttempt(connectionGeneration);
            }

            /*
             * An absence of new race events is not
             * a transport failure.
             *
             * Socket.IO handles transport heartbeats.
             * Incoming snapshots are still validated.
             */
        }
    }

    // ==================================================
    // INCOMING EVENT PROCESSING
    // ==================================================

    private void processIncomingEvent(
            String slug,
            long generation,
            Socket eventSocket,
            Object... arguments) {

        synchronized (connectionLock) {

            if (generation != connectionGeneration
                    || socket != eventSocket
                    || arguments == null
                    || arguments.length < 2) {

                return;
            }

            if (connectionStatus != ConnectionStatus.CONNECTED
                    && connectionStatus != ConnectionStatus.STALE) {

                return;
            }

            eventCount++;

            connectionMonitor.recordEvent(Instant.now());

            String eventName = String.valueOf(arguments[0]);

            if (!slug.equals(eventName)) {

                return;
            }

            Object payload = arguments[1];

            if (payload == null) {

                return;
            }

            String json = payload.toString();

            if (json.isBlank()
                    || json.length() > MAX_EVENT_LENGTH) {

                logger.warn(
                        "RaceFacer invalid timing event size"
                );

                changeStatus(
                        generation,
                        ConnectionStatus.STALE,
                        "Invalid RaceFacer timing event"
                );

                return;
            }

            Instant receivedAt = Instant.now();

            Optional<PendingSnapshot> parsedSnapshot;

            try {

                parsedSnapshot =
                        prepareSnapshot(json, receivedAt);

            } catch (RuntimeException exception) {

                logger.warn(
                        "RaceFacer event parsing failed: {}",
                        exception.getClass().getSimpleName()
                );

                changeStatus(
                        generation,
                        ConnectionStatus.STALE,
                        "Invalid RaceFacer timing data"
                );

                return;
            }

            if (parsedSnapshot.isEmpty()) {

                logger.info(
                        "RaceFacer event contains no participants"
                );

                if (latestSnapshot != null) {

                    changeStatus(
                            generation,
                            ConnectionStatus.STALE,
                            "RaceFacer race data unavailable"
                    );
                }

                return;
            }

            processPreparedSnapshot(
                    generation,
                    eventSocket,
                    parsedSnapshot.get()
            );
        }
    }

    // ==================================================
    // PREPARE SNAPSHOT
    // ==================================================

    private Optional<PendingSnapshot> prepareSnapshot(
            String json,
            Instant receivedAt) {

        RaceFacerDataParser.ProviderTimestamps timestamps =
                dataParser.parseTimestamps(json);

        Optional<LiveRaceSnapshot> parsed =
                dataParser.parse(json, receivedAt);

        if (parsed.isEmpty()) {

            return Optional.empty();
        }

        LiveRaceSnapshot snapshot = parsed.get();

        String fingerprint =
                dataParser.createFingerprint(snapshot);

        return Optional.of(
                new PendingSnapshot(
                        snapshot,
                        timestamps.dataTimestamp(),
                        timestamps.socketTimestamp(),
                        receivedAt,
                        fingerprint
                )
        );
    }

    // ==================================================
    // TIMESTAMP VALIDATION
    // ==================================================

    private void processPreparedSnapshot(
            long generation,
            Socket eventSocket,
            PendingSnapshot pending) {

        synchronized (connectionLock) {

            if (generation != connectionGeneration
                    || socket != eventSocket
                    || listener == null) {

                return;
            }

            Instant validationTime = Instant.now();

            ValidationResult result =
                    timestampValidator.validate(
                            pending.dataTimestamp(),
                            validationTime,
                            pending.fingerprint()
                    );

            if (result != ValidationResult.ACCEPTED) {

                handleRejectedSnapshot(
                        generation,
                        pending,
                        result
                );

                return;
            }

            /*
             * Check future clock offset against
             * the actual reception time as well.
             */

            ValidationResult receptionResult =
                    timestampValidator.validate(
                            pending.dataTimestamp(),
                            pending.receivedAt(),
                            pending.fingerprint()
                    );

            if (receptionResult != ValidationResult.ACCEPTED) {

                handleRejectedSnapshot(
                        generation,
                        pending,
                        receptionResult
                );

                return;
            }

            Instant effectiveTimestamp =
                    RaceFacerTimestampValidator
                            .effectiveDataTimestamp(
                                    pending.dataTimestamp(),
                                    pending.receivedAt()
                            );

            LiveRaceSnapshot snapshot =
                    withEffectiveTimestamp(
                            pending.snapshot(),
                            effectiveTimestamp
                    );

            if (latestSnapshot != null
                    && !snapshot.receivedAt().isAfter(
                    latestSnapshot.receivedAt()
            )) {

                handleRejectedSnapshot(
                        generation,
                        pending,
                        ValidationResult.OUT_OF_ORDER
                );

                return;
            }

            ValidationResult accepted =
                    timestampValidator.accept(
                            pending.dataTimestamp(),
                            validationTime,
                            pending.fingerprint()
                    );

            if (accepted != ValidationResult.ACCEPTED) {

                handleRejectedSnapshot(
                        generation,
                        pending,
                        accepted
                );

                return;
            }

            String previousSessionId =
                    sessionTracker.getSessionId();

            Optional<LiveRaceSnapshot> trackedSnapshot =
                    sessionTracker.accept(snapshot);

            if (trackedSnapshot.isEmpty()) {

                logger.warn(
                        "RaceFacer session identity uncertain: session={}, participants={}",
                        snapshot.sessionName(),
                        snapshot.entries().size()
                );

                changeStatus(
                        generation,
                        ConnectionStatus.STALE,
                        "RaceFacer session identity uncertain"
                );

                return;
            }

            LiveRaceSnapshot acceptedSnapshot =
                    trackedSnapshot.get();

            boolean sessionChanged =
                    previousSessionId != null

                    && !previousSessionId.equals(
                            acceptedSnapshot.sessionId()
                    );

            if (sessionChanged) {

                logger.info(
                        "RaceFacer new session confirmed: previous={}, current={}",
                        previousSessionId,
                        acceptedSnapshot.sessionId()
                );

                changeStatus(
                        generation,
                        ConnectionStatus.STALE,
                        "RaceFacer session changed"
                );
            }

            connectionMonitor.recordValidData(
                    effectiveTimestamp
            );

            publishSnapshot(
                    generation,
                    eventSocket,
                    acceptedSnapshot
            );

            if (connectionStatus != ConnectionStatus.CONNECTED) {

                changeStatus(
                        generation,
                        ConnectionStatus.CONNECTED,
                        "RaceFacer validated timing data available"
                );
            }
        }
    }

    // ==================================================
    // EFFECTIVE SNAPSHOT TIMESTAMP
    // ==================================================

    private LiveRaceSnapshot withEffectiveTimestamp(
            LiveRaceSnapshot snapshot,
            Instant effectiveTimestamp) {

        return new LiveRaceSnapshot(
                snapshot.providerType(),
                snapshot.sessionId(),
                snapshot.sessionName(),
                snapshot.sessionType(),
                snapshot.sessionStatus(),
                snapshot.durationMillis(),
                snapshot.elapsedTimeMillis(),
                snapshot.remainingTimeMillis(),
                snapshot.remainingLaps(),
                effectiveTimestamp,
                snapshot.entries()
        );
    }

    // ==================================================
    // REJECTED SNAPSHOTS
    // ==================================================

    private void handleRejectedSnapshot(
            long generation,
            PendingSnapshot pending,
            ValidationResult result) {

        if (result == ValidationResult.DUPLICATE) {

            duplicateSnapshotCount++;

            logger.debug(
                    "RaceFacer duplicate ignored: timestamp={}, duplicates={}",
                    pending.dataTimestamp(),
                    duplicateSnapshotCount
            );

            return;
        }

        rejectedSnapshotCount++;

        logger.warn(
                "RaceFacer snapshot rejected: reason={}, dataTimestamp={}, socketTimestamp={}, receivedAt={}, rejectedCount={}",
                result,
                pending.dataTimestamp(),
                pending.socketTimestamp(),
                pending.receivedAt(),
                rejectedSnapshotCount
        );

        if (result == ValidationResult.OUT_OF_ORDER
                && hasFreshAcceptedSnapshot(Instant.now())) {

            return;
        }

        changeStatus(
                generation,
                ConnectionStatus.STALE,
                "RaceFacer timestamp validation: " + result
        );
    }

    // ==================================================
    // ACCEPTED SNAPSHOT FRESHNESS
    // ==================================================

    private boolean hasFreshAcceptedSnapshot(Instant now) {

        if (latestSnapshot == null) {

            return false;
        }

        Duration age = Duration.between(
                latestSnapshot.receivedAt(),
                now
        );

        return !age.isNegative()
                && age.compareTo(
                RaceFacerTimestampValidator.MAX_DATA_AGE
        ) <= 0
                && timestampValidator.hasFreshData(now);
    }

    // ==================================================
    // SNAPSHOT PUBLICATION
    // ==================================================

    private void publishSnapshot(
            long generation,
            Socket eventSocket,
            LiveRaceSnapshot snapshot) {

        synchronized (connectionLock) {

            if (generation != connectionGeneration
                    || socket != eventSocket
                    || snapshot == null
                    || listener == null) {

                return;
            }

            if (snapshot.providerType()
                    != TimingProviderType.RACEFACER) {

                return;
            }

            if (snapshot.entries().isEmpty()) {

                return;
            }

            if (latestSnapshot != null
                    && !snapshot.receivedAt().isAfter(
                    latestSnapshot.receivedAt()
            )) {

                return;
            }

            latestSnapshot = snapshot;

            snapshotCount++;

            listener.onSnapshot(snapshot);

            logger.info(
                    "RaceFacer validated snapshot #{}: session={}, status={}, participants={}, remainingMs={}, dataTimestamp={}, dataAgeMs={}",
                    snapshotCount,
                    snapshot.sessionName(),
                    snapshot.sessionStatus(),
                    snapshot.entries().size(),
                    snapshot.remainingTimeMillis(),
                    snapshot.receivedAt(),
                    Duration.between(
                            snapshot.receivedAt(),
                            Instant.now()
                    ).toMillis()
            );
        }
    }

    // ==================================================
    // CONNECTION ATTEMPT PROTECTION
    // ==================================================

    private boolean isCurrentAttempt(
            long generation,
            long attemptId) {

        synchronized (connectionLock) {

            return connectionRequested
                    && generation == connectionGeneration
                    && attemptId == connectionAttemptId;
        }
    }

    private boolean isCurrentSocket(
            long generation,
            long attemptId,
            Socket candidateSocket) {

        synchronized (connectionLock) {

            return isCurrentAttempt(generation, attemptId)
                    && socket == candidateSocket;
        }
    }

    // ==================================================
    // CONNECTION STATUS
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

    // ==================================================
    // MANUAL DISCONNECTION
    // ==================================================

    @Override
    public synchronized void disconnect() {

        Socket previousSocket;

        Thread previousThread;

        synchronized (connectionLock) {

            ++connectionGeneration;

            ++connectionAttemptId;

            connectionRequested = false;

            currentSlug = null;

            nextReconnectAt = null;

            reconnectAttempt = 0;

            previousSocket = socket;

            previousThread = workerThread;

            socket = null;

            workerThread = null;

            latestSnapshot = null;

            initialSnapshot = null;

            trackSettings = null;

            initialLiveData = null;

            eventCount = 0;

            snapshotCount = 0;

            rejectedSnapshotCount = 0;

            duplicateSnapshotCount = 0;

            timestampValidator.reset();

            connectionMonitor.reset();

            sessionTracker.reset();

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

        if (previousThread != null
                && previousThread != Thread.currentThread()) {

            previousThread.interrupt();
        }

        closeSocket(previousSocket);

        logger.info(
                "RaceFacer connection closed; automatic reconnection cancelled"
        );
    }

    // ==================================================
    // SOCKET CLEANUP
    // ==================================================

    private void closeSocket(Socket targetSocket) {

        if (targetSocket == null) {

            return;
        }

        try {

            targetSocket.offAnyIncoming();

            targetSocket.off();

            targetSocket.disconnect();

        } catch (RuntimeException exception) {

            logger.warn(
                    "RaceFacer socket cleanup failed: {}",
                    exception.getClass().getSimpleName()
            );
        }
    }

    // ==================================================
    // GETTERS
    // ==================================================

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

    public int getReconnectAttempt() {

        synchronized (connectionLock) {

            return reconnectAttempt;
        }
    }

    public Optional<Instant> getNextReconnectAt() {

        synchronized (connectionLock) {

            return Optional.ofNullable(nextReconnectAt);
        }
    }

    // ==================================================
    // APPLICATION SHUTDOWN
    // ==================================================

    @PreDestroy
    @Override
    public void close() {

        disconnect();
    }

    // ==================================================
    // URL ENCODING
    // ==================================================

    private String encode(String value) {

        return URLEncoder.encode(
                value,
                StandardCharsets.UTF_8
        );
    }

    // ==================================================
    // PENDING SNAPSHOT
    // ==================================================

    private record PendingSnapshot(
            LiveRaceSnapshot snapshot,
            Instant dataTimestamp,
            Instant socketTimestamp,
            Instant receivedAt,
            String fingerprint
    ) {
    }
}