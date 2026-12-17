package com.kartingengineer.app.provider.racefacer;

import io.socket.client.IO;
import io.socket.client.Socket;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;

import java.time.Duration;
import java.time.Instant;

import java.util.Objects;
import java.util.Scanner;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class RaceFacerTimestampDiagnostic {

    private static final String BASE_URL =
            "https://live.racefacer.com";

    private static final String SOCKET_URL =
            "https://live.racefacer.com:3123";

    private static final int MAX_EVENT_LENGTH =
            2_000_000;

    private static final JsonMapper mapper =
            JsonMapper.builder().build();

    private static final HttpClient httpClient =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    private static Instant previousDataTimestamp;

    private static Instant previousSocketTimestamp;

    private static Instant previousReceivedAt;

    private static JsonNode previousRuns;

    private static long eventCount;

    public static void main(String[] args) {

        System.out.println("==============================");
        System.out.println("RACEFACER TIMESTAMP DIAGNOSTIC");
        System.out.println("==============================");

        try {

            Scanner scanner = new Scanner(System.in);

            System.out.println("Enter RaceFacer Live Timing URL:");

            String url = scanner.nextLine().trim();

            String slug = extractSlug(url);

            System.out.println("Track slug: " + slug);

            loadInitialData(slug);

            connectToSocket(slug);

        } catch (Exception exception) {

            System.err.println(
                    "Diagnostic failed: "
                            + exception.getMessage()
            );
        }
    }

    // ==================================================
    // URL VALIDATION
    // ==================================================

    private static String extractSlug(String url) {

        URI uri = URI.create(url);

        if (!"https".equalsIgnoreCase(uri.getScheme())

                || !"live.racefacer.com"
                .equalsIgnoreCase(uri.getHost())

                || uri.getUserInfo() != null

                || (uri.getPort() != -1
                && uri.getPort() != 443)) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer URL"
            );
        }

        String path = uri.getPath();

        if (path == null || path.isBlank()) {

            throw new IllegalArgumentException(
                    "RaceFacer slug is missing"
            );
        }

        String slug = path.replaceAll("^/+|/+$", "");

        if (!slug.matches("[a-zA-Z0-9_-]{1,512}")) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer slug"
            );
        }

        return slug;
    }

    // ==================================================
    // INITIAL HTTP DATA
    // ==================================================

    private static void loadInitialData(String slug)
            throws Exception {

        String url = BASE_URL
                + "/ajax/live-data?slug="
                + URLEncoder.encode(
                slug,
                StandardCharsets.UTF_8
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json")
                .GET()
                .build();

        Instant requestStartedAt = Instant.now();

        HttpResponse<String> response =
                httpClient.send(
                        request,
                        HttpResponse.BodyHandlers.ofString(
                                StandardCharsets.UTF_8
                        )
                );

        Instant receivedAt = Instant.now();

        System.out.println(
                "HTTP status: " + response.statusCode()
        );

        System.out.println(
                "HTTP request duration: "
                        + Duration.between(
                        requestStartedAt,
                        receivedAt
                ).toMillis()
                        + " ms"
        );

        if (response.statusCode() != 200) {

            throw new IllegalStateException(
                    "RaceFacer HTTP request failed"
            );
        }

        inspectPayload(
                "INITIAL HTTP DATA",
                response.body(),
                receivedAt
        );
    }

    // ==================================================
    // SOCKET CONNECTION
    // ==================================================

    private static void connectToSocket(String slug)
            throws Exception {

        IO.Options options = new IO.Options();

        options.path = "/socket.io/";
        options.reconnection = false;
        options.forceNew = true;
        options.timeout = 15000;

        Socket socket = IO.socket(
                URI.create(SOCKET_URL),
                options
        );

        CountDownLatch connectionLatch =
                new CountDownLatch(1);

        CountDownLatch disconnectLatch =
                new CountDownLatch(1);

        AtomicBoolean connected =
                new AtomicBoolean(false);

        socket.on(Socket.EVENT_CONNECT, arguments -> {

            connected.set(true);

            System.out.println(
                    "SOCKET CONNECTED: " + Instant.now()
            );

            socket.emit("join", slug);

            System.out.println(
                    "Join event sent for: " + slug
            );

            connectionLatch.countDown();
        });

        socket.on(Socket.EVENT_CONNECT_ERROR, arguments -> {

            System.err.println(
                    "RaceFacer socket connection failed"
            );

            connectionLatch.countDown();

            disconnectLatch.countDown();
        });

        socket.on(Socket.EVENT_DISCONNECT, arguments -> {

            System.out.println(
                    "SOCKET DISCONNECTED: " + Instant.now()
            );

            disconnectLatch.countDown();
        });

        socket.onAnyIncoming(arguments -> {

            Instant receivedAt = Instant.now();

            if (arguments == null
                    || arguments.length < 2) {

                return;
            }

            String eventName =
                    String.valueOf(arguments[0]);

            if (!slug.equals(eventName)) {

                return;
            }

            Object payload = arguments[1];

            if (payload == null) {

                return;
            }

            inspectPayload(
                    "SOCKET EVENT",
                    payload.toString(),
                    receivedAt
            );
        });

        try {

            socket.connect();

            boolean connectionCompleted =
                    connectionLatch.await(
                            20,
                            TimeUnit.SECONDS
                    );

            if (!connectionCompleted || !connected.get()) {

                System.err.println(
                        "Socket connection unavailable"
                );

                return;
            }

            System.out.println(
                    "Collecting timestamp data for 300 seconds..."
            );

            disconnectLatch.await(
                    300,
                    TimeUnit.SECONDS
            );

        } finally {

            socket.offAnyIncoming();

            socket.off();

            socket.disconnect();
        }

        System.out.println("==============================");

        System.out.println(
                "Total inspected payloads: " + eventCount
        );

        System.out.println("Diagnostic completed.");

        System.out.println("==============================");
    }

    // ==================================================
    // TIMESTAMP ANALYSIS
    // ==================================================

    private static synchronized void inspectPayload(
            String source,
            String json,
            Instant receivedAt) {

        if (json == null
                || json.isBlank()
                || json.length() > MAX_EVENT_LENGTH) {

            System.out.println("Invalid payload size");

            return;
        }

        try {

            JsonNode root = mapper.readTree(json);

            JsonNode data = root.path("data");

            if (!data.isObject()) {

                System.out.println("Missing data object");

                return;
            }

            eventCount++;

            Instant dataTimestamp =
                    readTimestamp(
                            data,
                            "timestamp"
                    );

            Instant socketTimestamp =
                    readTimestamp(
                            data,
                            "timestamp_socket"
                    );

            JsonNode runs = data.path("runs");

            int participants = runs.isArray()
                    ? runs.size()
                    : 0;

            System.out.println();

            System.out.println(
                    "========================================"
            );

            System.out.println(
                    "UPDATE #" + eventCount
            );

            System.out.println(
                    "Source: " + source
            );

            System.out.println(
                    "Session: "
                            + data.path("event_name")
                            .asText("-")
            );

            System.out.println(
                    "Session status: "
                            + data.path("status_string")
                            .asText("-")
            );

            System.out.println(
                    "Participants: " + participants
            );

            System.out.println(
                    "Remaining seconds: "
                            + data.path("time_left_in_seconds")
                            .asText("-")
            );

            System.out.println(
                    "Received at: " + receivedAt
            );

            System.out.println(
                    "timestamp raw: "
                            + data.path("timestamp")
                            .asText("-")
            );

            System.out.println(
                    "timestamp_socket raw: "
                            + data.path("timestamp_socket")
                            .asText("-")
            );

            System.out.println(
                    "Data timestamp: " + dataTimestamp
            );

            System.out.println(
                    "Socket timestamp: " + socketTimestamp
            );

            printDifference(
                    "Data age at reception",
                    dataTimestamp,
                    receivedAt
            );

            printDifference(
                    "Socket age at reception",
                    socketTimestamp,
                    receivedAt
            );

            printDifference(
                    "Data to socket difference",
                    dataTimestamp,
                    socketTimestamp
            );

            printDifference(
                    "Time since previous reception",
                    previousReceivedAt,
                    receivedAt
            );

            printDifference(
                    "Data timestamp progression",
                    previousDataTimestamp,
                    dataTimestamp
            );

            printDifference(
                    "Socket timestamp progression",
                    previousSocketTimestamp,
                    socketTimestamp
            );

            printTimestampOrder(
                    "Data timestamp order",
                    previousDataTimestamp,
                    dataTimestamp
            );

            printTimestampOrder(
                    "Socket timestamp order",
                    previousSocketTimestamp,
                    socketTimestamp
            );

            if (previousRuns == null) {

                System.out.println(
                        "Participant data changed: FIRST UPDATE"
                );

            } else {

                System.out.println(
                        "Participant data changed: "
                                + !Objects.equals(
                                previousRuns,
                                runs
                        )
                );
            }

            previousDataTimestamp = dataTimestamp;

            previousSocketTimestamp = socketTimestamp;

            previousReceivedAt = receivedAt;

            previousRuns = runs;

            System.out.println(
                    "========================================"
            );

        } catch (RuntimeException exception) {

            System.err.println(
                    "Payload inspection failed: "
                            + exception.getClass()
                            .getSimpleName()
            );
        }
    }

    // ==================================================
    // TIMESTAMP EXTRACTION
    // ==================================================

    private static Instant readTimestamp(
            JsonNode data,
            String fieldName) {

        JsonNode node = data.get(fieldName);

        if (node == null
                || node.isNull()
                || !node.isValueNode()) {

            return null;
        }

        try {

            long seconds = Long.parseLong(
                    node.asText().trim()
            );

            if (seconds <= 0) {

                return null;
            }

            return Instant.ofEpochSecond(seconds);

        } catch (RuntimeException exception) {

            return null;
        }
    }

    // ==================================================
    // TIME DIFFERENCE
    // ==================================================

    private static void printDifference(
            String label,
            Instant first,
            Instant second) {

        if (first == null || second == null) {

            System.out.println(
                    label + ": UNAVAILABLE"
            );

            return;
        }

        long difference;

        try {

            difference = Duration.between(
                    first,
                    second
            ).toMillis();

        } catch (ArithmeticException exception) {

            System.out.println(
                    label + ": INVALID"
            );

            return;
        }

        System.out.println(
                label + ": " + difference + " ms"
        );
    }

    // ==================================================
    // TIMESTAMP ORDER
    // ==================================================

    private static void printTimestampOrder(
            String label,
            Instant previous,
            Instant current) {

        String status;

        if (current == null) {

            status = "MISSING";

        } else if (previous == null) {

            status = "FIRST";

        } else if (current.isAfter(previous)) {

            status = "NEWER";

        } else if (current.equals(previous)) {

            status = "SAME";

        } else {

            status = "OLDER";
        }

        System.out.println(
                label + ": " + status
        );
    }
}