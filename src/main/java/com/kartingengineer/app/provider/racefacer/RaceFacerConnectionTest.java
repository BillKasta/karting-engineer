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
import java.util.Arrays;
import java.util.Scanner;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class RaceFacerConnectionTest {

    private static final String BASE_URL =
            "https://live.racefacer.com";

    private static final String SOCKET_URL =
            "https://live.racefacer.com:3123";

    private static final JsonMapper mapper =
            JsonMapper.builder().build();

    private static final HttpClient httpClient =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public static void main(String[] args) {

        System.out.println("==============================");
        System.out.println(" RACEFACER CONNECTION TEST");
        System.out.println("==============================");

        try {

            Scanner scanner = new Scanner(System.in);

            System.out.println("Enter Live Timing URL:");

            String liveUrl = scanner.nextLine().trim();

            String slug = extractSlug(liveUrl);

            System.out.println(
                    "Slug extracted successfully: " + slug
            );

            System.out.println();

            loadSettings(slug);

            loadLiveData(slug);

            connectToSocket(slug);

        } catch (Exception exception) {

            System.err.println("==============================");
            System.err.println("CONNECTION ERROR");

            System.err.println(
                    exception.getClass().getSimpleName()
            );

            System.err.println("==============================");
        }
    }

    private static String extractSlug(String liveUrl) {

        URI uri = URI.create(liveUrl);

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"live.racefacer.com"
                .equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null
                || (uri.getPort() != -1
                && uri.getPort() != 443)) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer URL."
            );
        }

        String path = uri.getPath();

        if (path == null || path.isBlank()) {

            throw new IllegalArgumentException(
                    "RaceFacer slug not found."
            );
        }

        String slug = path.replaceAll("^/+|/+$", "");

        if (!slug.matches("[a-zA-Z0-9_-]+")) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer slug."
            );
        }

        return slug;
    }

    private static void loadSettings(String slug)
            throws Exception {

        System.out.println("==============================");
        System.out.println("LOADING TRACK SETTINGS");

        String url = BASE_URL
                + "/ajax/settings?slug="
                + encode(slug);

        JsonNode response = sendGetRequest(url);

        JsonNode data = response.path("data");

        System.out.println(
                "Track Name: "
                        + data.path("track_name").asText("-")
        );

        System.out.println(
                "Track Location: "
                        + data.path("track_location").asText("-")
        );

        System.out.println(
                "Track Length: "
                        + data.path("track_length").asText("-")
        );

        System.out.println(
                "Endurance Support: "
                        + data.path("has_endurances").asText("-")
        );

        System.out.println(
                "Server Timestamp: "
                        + data.path("server_timestamp").asText("-")
        );

        System.out.println("==============================");
        System.out.println();
    }

    private static void loadLiveData(String slug)
            throws Exception {

        System.out.println("==============================");
        System.out.println("LOADING INITIAL LIVE DATA");

        String url = BASE_URL
                + "/ajax/live-data?slug="
                + encode(slug);

        JsonNode response = sendGetRequest(url);

        JsonNode data = response.path("data");

        System.out.println(
                "Socket Timestamp: "
                        + data.path("timestamp_socket").asText("-")
        );

        System.out.println(
                "Remaining Time: "
                        + data.path("time_left_in_seconds")
                        .asText("-")
                        + " seconds"
        );

        System.out.println();

        System.out.println("Full Live Data JSON:");

        System.out.println(
                response.toPrettyString()
        );

        System.out.println("==============================");
        System.out.println();
    }

    private static JsonNode sendGetRequest(String url)
            throws Exception {

        HttpRequest request =
                HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(15))
                        .header("Accept", "application/json")
                        .GET()
                        .build();

        HttpResponse<String> response =
                httpClient.send(
                        request,
                        HttpResponse.BodyHandlers.ofString()
                );

        System.out.println(
                "HTTP Status: " + response.statusCode()
        );

        if (response.statusCode() != 200) {

            throw new IllegalStateException(
                    "HTTP request failed."
            );
        }

        String contentType = response.headers()
                .firstValue("Content-Type")
                .orElse("");

        System.out.println(
                "Content-Type: " + contentType
        );

        if (!contentType.toLowerCase()
                .contains("application/json")) {

            throw new IllegalStateException(
                    "Server did not return JSON."
            );
        }

        return mapper.readTree(response.body());
    }

    private static void connectToSocket(String slug)
            throws Exception {

        System.out.println("==============================");
        System.out.println("CONNECTING TO SOCKET.IO");
        System.out.println("==============================");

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

        AtomicBoolean connectionSucceeded =
                new AtomicBoolean(false);

        socket.on(Socket.EVENT_CONNECT, arguments -> {

            connectionSucceeded.set(true);

            System.out.println();

            System.out.println(
                    "CONNECTED TO RACEFACER"
            );

            System.out.println(
                    "Sending join event for: " + slug
            );

            socket.emit("join", slug);

            System.out.println(
                    "Join event sent."
            );

            System.out.println(
                    "Waiting for timing events..."
            );

            System.out.println();

            connectionLatch.countDown();
        });

        socket.on(Socket.EVENT_CONNECT_ERROR, arguments -> {

            System.err.println(
                    "SOCKET.IO CONNECTION ERROR"
            );

            for (Object argument : arguments) {

                if (argument != null) {

                    System.err.println(
                            argument.getClass()
                                    .getSimpleName()
                    );
                }
            }

            connectionLatch.countDown();

            disconnectLatch.countDown();
        });

        socket.on(Socket.EVENT_DISCONNECT, arguments -> {

            System.out.println(
                    "DISCONNECTED FROM RACEFACER"
            );

            disconnectLatch.countDown();
        });

        socket.onAnyIncoming(arguments -> {

            if (arguments.length == 0) {

                return;
            }

            System.out.println("==============================");
            System.out.println("RACEFACER EVENT RECEIVED");

            System.out.println(
                    "Event: " + arguments[0]
            );

            Object[] eventData = Arrays.copyOfRange(
                    arguments,
                    1,
                    arguments.length
            );

            for (Object value : eventData) {

                System.out.println(
                        "Data: " + value
                );
            }

            System.out.println("==============================");
            System.out.println();
        });

        try {

            socket.connect();

            boolean connectionCompleted =
                    connectionLatch.await(
                            20,
                            TimeUnit.SECONDS
                    );

            if (!connectionCompleted) {

                System.err.println(
                        "Socket.IO connection timed out."
                );

                return;
            }

            if (!connectionSucceeded.get()) {

                return;
            }

            System.out.println(
                    "Listening for events for 120 seconds."
            );

            disconnectLatch.await(
                    120,
                    TimeUnit.SECONDS
            );

        } finally {

            socket.disconnect();

            socket.off();

            socket.offAnyIncoming();
        }

        System.out.println();
        System.out.println("RaceFacer test completed.");
    }

    private static String encode(String value) {

        return URLEncoder.encode(
                value,
                StandardCharsets.UTF_8
        );
    }
}