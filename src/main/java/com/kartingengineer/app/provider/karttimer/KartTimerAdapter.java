package com.kartingengineer.app.provider.karttimer;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.LiveTimingProvider;
import com.kartingengineer.app.provider.common.*;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

import java.io.IOException;

import java.net.CookieManager;
import java.net.CookiePolicy;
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
public class KartTimerAdapter
        implements LiveTimingProvider {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    KartTimerAdapter.class
            );

    private static final String BASE_URL =
            "https://kart-timer.com";

    private static final long POLLING_INTERVAL_MILLIS =
            2000L;

    private final KartTimerDataParser dataParser;

    private final Object connectionLock =
            new Object();

    private ConnectionStatus connectionStatus =
            ConnectionStatus.DISCONNECTED;

    private LiveTimingListener listener;

    private KartTimerDataParser.RaceInformation
            latestRaceInformation;

    private Thread workerThread;

    private long connectionGeneration;

    private long successfulRequests;

    public KartTimerAdapter(
            KartTimerDataParser dataParser) {

        this.dataParser = dataParser;
    }

    @Override
    public TimingProviderType getProviderType() {

        return TimingProviderType.KART_TIMER;
    }

    @Override
    public synchronized void connect(
            DetectedTimingProvider connection,
            LiveTimingListener listener) {

        Objects.requireNonNull(connection);
        Objects.requireNonNull(listener);

        if (connection.providerType()
                != TimingProviderType.KART_TIMER) {

            throw new IllegalArgumentException(
                    "Invalid provider for Kart-Timer adapter"
            );
        }

        String trackId =
                connection.connectionIdentifier();

        if (!trackId.matches("[0-9]{1,10}")
                || trackId.matches("0+")) {

            throw new IllegalArgumentException(
                    "Invalid Kart-Timer track ID"
            );
        }

        disconnect();

        synchronized (connectionLock) {

            long generation =
                    ++connectionGeneration;

            this.listener = listener;

            latestRaceInformation = null;

            successfulRequests = 0;

            connectionStatus =
                    ConnectionStatus.CONNECTING;

            listener.onConnectionStatusChanged(
                    connectionStatus,
                    "Connecting to Kart-Timer"
            );

            workerThread = Thread.ofVirtual()

                    .name("kart-timer-live-timing")

                    .unstarted(() ->
                            runConnection(
                                    trackId,
                                    generation
                            )
                    );

            workerThread.start();
        }
    }

    private void runConnection(
            String trackId,
            long generation) {

        CookieManager cookieManager =
                new CookieManager(
                        null,
                        CookiePolicy.ACCEPT_ORIGINAL_SERVER
                );

        try (HttpClient httpClient =
                     HttpClient.newBuilder()

                             .cookieHandler(cookieManager)

                             .connectTimeout(
                                     Duration.ofSeconds(10)
                             )

                             .followRedirects(
                                     HttpClient.Redirect.NEVER
                             )

                             .build()) {

            initializeSession(
                    httpClient,
                    trackId
            );

            if (!isCurrentConnection(generation)) {

                return;
            }

            logger.info(
                    "Kart-Timer HTTP session initialized"
            );

            while (isCurrentConnection(generation)
                    && !Thread.currentThread().isInterrupted()) {

                String response =
                        fetchRaceData(
                                httpClient,
                                trackId
                        );

                KartTimerDataParser.RaceInformation
                        raceInformation =
                        dataParser.parse(response);

                processRaceInformation(
                        generation,
                        raceInformation
                );

                Thread.sleep(
                        POLLING_INTERVAL_MILLIS
                );
            }

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            changeStatus(
                    generation,
                    ConnectionStatus.DISCONNECTED,
                    "Kart-Timer connection interrupted"
            );

        } catch (IOException | RuntimeException exception) {

            logger.warn(
                    "Kart-Timer connection failed: {}",
                    exception.getClass().getSimpleName()
            );

            changeStatus(
                    generation,
                    ConnectionStatus.ERROR,
                    "Kart-Timer connection failed"
            );

        } finally {

            synchronized (connectionLock) {

                if (generation == connectionGeneration) {

                    workerThread = null;
                }
            }
        }
    }

    private void initializeSession(
            HttpClient httpClient,
            String trackId)
            throws IOException, InterruptedException {

        HttpRequest request =
                HttpRequest.newBuilder(
                                URI.create(
                                        buildPageUrl(trackId)
                                )
                        )

                        .timeout(Duration.ofSeconds(20))

                        .header(
                                "Accept",
                                "text/html"
                        )

                        .GET()

                        .build();

        HttpResponse<Void> response =
                httpClient.send(

                        request,

                        HttpResponse.BodyHandlers.discarding()
                );

        if (response.statusCode() != 200) {

            throw new IOException(
                    "Kart-Timer session initialization failed"
            );
        }
    }

    private String fetchRaceData(
            HttpClient httpClient,
            String trackId)
            throws IOException, InterruptedException {

        String url = BASE_URL

                + "/drivers/ajax.php"

                + "?p=livescreen"

                + "&track="

                + encode(trackId)

                + "&target=updaterace";

        HttpRequest request =
                HttpRequest.newBuilder(
                                URI.create(url)
                        )

                        .timeout(Duration.ofSeconds(15))

                        .header(
                                "Accept",
                                "application/json"
                        )

                        .header(
                                "X-Requested-With",
                                "XMLHttpRequest"
                        )

                        .header(
                                "Origin",
                                BASE_URL
                        )

                        .header(
                                "Referer",
                                buildPageUrl(trackId)
                        )

                        .header(
                                "Cache-Control",
                                "no-cache"
                        )

                        .POST(
                                HttpRequest.BodyPublishers.noBody()
                        )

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
                    "Kart-Timer polling request failed"
            );
        }

        String contentType =
                response.headers()

                        .firstValue("Content-Type")

                        .orElse("");

        if (!contentType.toLowerCase(Locale.ROOT)
                .contains("application/json")) {

            throw new IOException(
                    "Invalid Kart-Timer response content type"
            );
        }

        return response.body();
    }

    private void processRaceInformation(
            long generation,
            KartTimerDataParser.RaceInformation information) {

        synchronized (connectionLock) {

            if (generation != connectionGeneration) {

                return;
            }

            latestRaceInformation = information;

            successfulRequests++;

            if (connectionStatus
                    != ConnectionStatus.CONNECTED) {

                changeStatus(
                        generation,
                        ConnectionStatus.CONNECTED,
                        "Kart-Timer polling connected"
                );
            }

            if (successfulRequests <= 5
                    || successfulRequests % 30 == 0) {

                logger.info(
                        "Kart-Timer poll #{}: participants={}",
                        successfulRequests,
                        information.participantCount()
                );
            }

            /*
             * Participant conversion into LiveRaceSnapshot
             * will be implemented after the real results
             * schema has been verified.
             */
        }
    }

    private String buildPageUrl(
            String trackId) {

        return BASE_URL

                + "/drivers/?p=livescreen&track="

                + encode(trackId);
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

        Thread previousThread;

        synchronized (connectionLock) {

            ++connectionGeneration;

            previousThread = workerThread;

            workerThread = null;

            latestRaceInformation = null;

            successfulRequests = 0;

            connectionStatus =
                    ConnectionStatus.DISCONNECTED;

            if (listener != null) {

                listener.onConnectionStatusChanged(
                        connectionStatus,
                        "Kart-Timer disconnected"
                );
            }

            listener = null;
        }

        if (previousThread != null) {

            previousThread.interrupt();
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

        /*
         * No participant snapshot is published until
         * the real participant schema is verified.
         */

        return Optional.empty();
    }

    public Optional<KartTimerDataParser.RaceInformation>
    getLatestRaceInformation() {

        synchronized (connectionLock) {

            return Optional.ofNullable(
                    latestRaceInformation
            );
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