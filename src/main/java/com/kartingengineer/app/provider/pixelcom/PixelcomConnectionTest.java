package com.kartingengineer.app.provider.pixelcom;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Scanner;

public class PixelcomConnectionTest {

    private static final String BASE_URL =
            "https://livetiming.pixelcom.io";

    private static final JsonMapper mapper =
            JsonMapper.builder().build();

    private static final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public static void main(String[] args) {

        System.out.println("==============================");
        System.out.println(" PIXELCOM CONNECTION TEST");
        System.out.println("==============================");

        try {

            Scanner scanner = new Scanner(System.in);

            System.out.println("Enter Live Timing URL:");

            String liveUrl = scanner.nextLine().trim();

            String token = extractToken(liveUrl);

            System.out.println("Token extracted successfully.");

            String channel = resolveToken(token);

            System.out.println("Channel resolved successfully.");

            connectToStream(token, channel);

        } catch (Exception exception) {

            System.err.println("CONNECTION ERROR");

            System.err.println(
                    exception.getClass().getSimpleName()
            );
        }
    }

    private static String extractToken(String liveUrl) {

        URI uri = URI.create(liveUrl);

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"livetiming.pixelcom.io"
                .equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null
                || (uri.getPort() != -1
                && uri.getPort() != 443)) {

            throw new IllegalArgumentException(
                    "Invalid Pixelcom URL."
            );
        }

        String query = uri.getRawQuery();

        if (query == null) {

            throw new IllegalArgumentException(
                    "URL does not contain parameters."
            );
        }

        for (String parameter : query.split("&")) {

            String[] parts = parameter.split("=", 2);

            if (parts.length == 2
                    && parts[0].equals("token")) {

                String token = URLDecoder.decode(
                        parts[1],
                        StandardCharsets.UTF_8
                );

                if (token.isBlank()) {

                    throw new IllegalArgumentException(
                            "Empty token."
                    );
                }

                return token;
            }
        }

        throw new IllegalArgumentException(
                "Pixelcom token not found."
        );
    }

    private static String resolveToken(String token)
            throws Exception {

        String url = BASE_URL
                + "/api/resolve-token?token="
                + encode(token);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );

        System.out.println(
                "Resolve token HTTP status: "
                        + response.statusCode()
        );

        if (response.statusCode() != 200) {

            throw new IllegalStateException(
                    "Token resolution failed."
            );
        }

        JsonNode json = mapper.readTree(response.body());

        if (!json.path("isDeactivated").isBoolean()
                || !json.path("isNotRegistered").isBoolean()
                || json.path("isDeactivated").asBoolean()
                || json.path("isNotRegistered").asBoolean()) {

            throw new IllegalStateException(
                    "Token unavailable or invalid response."
            );
        }

        String channel =
                json.path("channel").asText("");

        if (channel.isBlank()) {

            throw new IllegalStateException(
                    "Channel not found."
            );
        }

        return channel;
    }

    private static void connectToStream(
            String token,
            String channel
    ) throws Exception {

        String streamUrl = BASE_URL
                + "/stream?channel=" + encode(channel)
                + "&subscribeKey=" + encode(token)
                + "&token=" + encode(token);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(streamUrl))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .GET()
                .build();

        System.out.println("Connecting to SSE stream...");

        HttpResponse<InputStream> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofInputStream()
        );

        System.out.println(
                "Stream HTTP status: "
                        + response.statusCode()
        );

        try (InputStream input = response.body()) {

            if (response.statusCode() != 200) {

                throw new IllegalStateException(
                        "SSE connection failed."
                );
            }

            String contentType = response.headers()
                    .firstValue("Content-Type")
                    .orElse("");

            if (!contentType.startsWith("text/event-stream")) {

                throw new IllegalStateException(
                        "Invalid stream content type."
                );
            }

            System.out.println("CONNECTED TO PIXELCOM");
            System.out.println("Waiting for timing events...");
            System.out.println();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            input,
                            StandardCharsets.UTF_8
                    )
            )) {

                String line;

                StringBuilder eventData =
                        new StringBuilder();

                int receivedEvents = 0;

                while ((line = reader.readLine()) != null) {

                    if (line.startsWith("data:")) {

                        if (!eventData.isEmpty()) {

                            eventData.append("\n");
                        }

                        String value = line.substring(5);

                        if (value.startsWith(" ")) {

                            value = value.substring(1);
                        }

                        eventData.append(value);

                    } else if (line.isEmpty()
                            && !eventData.isEmpty()) {

                        processMessage(
                                eventData.toString()
                        );

                        eventData.setLength(0);

                        receivedEvents++;

                        if (receivedEvents >= 5) {

                            break;
                        }
                    }
                }
            }
        }

        System.out.println("SSE connection closed.");
    }

    private static void processMessage(String message) {

        try {

            JsonNode json = mapper.readTree(message);

            String header = json.path("Header").asText("");

            switch (header) {

                case "aa58005" -> printTimingData(json);

                case "aa58002" -> printRaceStatus(json);

                default -> System.out.println(
                        "Unknown message type."
                );
            }

        } catch (Exception exception) {

            System.err.println("Unable to parse message.");
        }
    }

    private static void printTimingData(JsonNode json) {

        System.out.println("==============================");
        System.out.println("LIVE TIMING UPDATE");

        System.out.println(
                "Race Type: "
                        + json.path("RaceType").asText("")
        );

        System.out.println(
                "Elapsed Time: "
                        + json.path("ElapsedTime")
                        + " ms"
        );

        System.out.println(
                "Remaining Time: "
                        + json.path("RemainingTime")
                        + " ms"
        );

        System.out.println(
                "Drivers: "
                        + json.path("DriversCount")
        );

        System.out.println("------------------------------");

        JsonNode drivers = json.path("DriverList");

        for (JsonNode driver : drivers) {

            System.out.printf(
                    "P%-3s | Kart #%-3s | Laps: %-3s"
                            + " | Last: %-10s | Best: %-10s%n",

                    driver.path("P").asText("-"),
                    driver.path("KN").asText("-"),
                    driver.path("L").asText("-"),
                    driver.path("LT").asText("-"),
                    driver.path("BT").asText("-")
            );
        }

        System.out.println();
    }

    private static void printRaceStatus(JsonNode json) {

        System.out.println("==============================");

        System.out.println("RACE STATUS UPDATE");

        System.out.println(
                "Status: "
                        + json.path("Status").asText("")
        );

        System.out.println("==============================");
    }

    private static String encode(String value) {

        return URLEncoder.encode(
                value,
                StandardCharsets.UTF_8
        );
    }
}