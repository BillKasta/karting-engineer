package com.kartingengineer.app.provider.karttimer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Scanner;

public class KartTimerConnectionTest {

    private static final String BASE_URL =
            "https://kart-timer.com";

    private static final int MAX_REQUESTS = 5;

    private static final long POLLING_INTERVAL_MILLIS =
            2000;

    private static final JsonMapper mapper =
            JsonMapper.builder().build();

    private static final CookieManager cookieManager =
            new CookieManager(
                    null,
                    CookiePolicy.ACCEPT_ORIGINAL_SERVER
            );

    private static final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .cookieHandler(cookieManager)
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public static void main(String[] args) {

        System.out.println("==============================");
        System.out.println(" KART-TIMER CONNECTION TEST");
        System.out.println("==============================");

        try {

            Scanner scanner = new Scanner(System.in);

            System.out.println("Enter Live Timing URL:");

            String liveUrl = scanner.nextLine().trim();

            String trackId = extractTrackId(liveUrl);

            System.out.println(
                    "Track ID extracted successfully: "
                            + trackId
            );

            System.out.println();

            initializeSession(trackId);

            startPolling(trackId);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            System.out.println(
                    "Connection test interrupted."
            );

        } catch (Exception exception) {

            System.err.println("==============================");
            System.err.println("CONNECTION ERROR");

            System.err.println(
                    exception.getClass().getSimpleName()
            );

            System.err.println("==============================");
        }
    }

    private static String extractTrackId(String liveUrl) {

        URI uri = URI.create(liveUrl);

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"kart-timer.com"
                .equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null
                || (uri.getPort() != -1
                && uri.getPort() != 443)) {

            throw new IllegalArgumentException(
                    "Invalid Kart-Timer URL."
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
                    && parts[0].equals("track")) {

                String trackId = URLDecoder.decode(
                        parts[1],
                        StandardCharsets.UTF_8
                );

                if (!trackId.matches("[0-9]+")) {

                    throw new IllegalArgumentException(
                            "Invalid track ID."
                    );
                }

                return trackId;
            }
        }

        throw new IllegalArgumentException(
                "Track ID not found."
        );
    }

    private static void initializeSession(String trackId)
            throws Exception {

        System.out.println("==============================");
        System.out.println("INITIALIZING HTTP SESSION");
        System.out.println("==============================");

        String pageUrl = buildPageUrl(trackId);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(pageUrl))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "text/html")
                .GET()
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString(
                        StandardCharsets.UTF_8
                )
        );

        System.out.println(
                "Page HTTP Status: "
                        + response.statusCode()
        );

        if (response.statusCode() != 200) {

            throw new IllegalStateException(
                    "Session initialization failed."
            );
        }

        boolean sessionCookieFound =
                cookieManager.getCookieStore()
                        .getCookies()
                        .stream()
                        .anyMatch(cookie ->
                                cookie.getName()
                                        .equalsIgnoreCase(
                                                "PHPSESSID"
                                        )
                        );

        System.out.println(
                "Stored cookies: "
                        + cookieManager.getCookieStore()
                        .getCookies()
                        .size()
        );

        System.out.println(
                "PHP session cookie found: "
                        + sessionCookieFound
        );

        System.out.println(
                "Initial page loaded successfully."
        );

        System.out.println();
    }

    private static void startPolling(String trackId)
            throws Exception {

        System.out.println("==============================");
        System.out.println("STARTING HTTP POLLING");
        System.out.println("==============================");

        System.out.println(
                "Polling interval: "
                        + POLLING_INTERVAL_MILLIS
                        + " ms"
        );

        System.out.println();

        for (int requestNumber = 1;
             requestNumber <= MAX_REQUESTS;
             requestNumber++) {

            System.out.println("==============================");

            System.out.println(
                    "REQUEST "
                            + requestNumber
                            + " / "
                            + MAX_REQUESTS
            );

            JsonNode response = fetchRaceData(trackId);

            if (requestNumber == 1) {

                System.out.println(
                        "CONNECTED TO KART-TIMER"
                );

                System.out.println();
            }

            processRaceData(response);

            if (requestNumber < MAX_REQUESTS) {

                Thread.sleep(POLLING_INTERVAL_MILLIS);
            }
        }

        System.out.println("==============================");
        System.out.println("KART-TIMER TEST COMPLETED");
        System.out.println("==============================");
    }

    private static JsonNode fetchRaceData(String trackId)
            throws Exception {

        String url = BASE_URL
                + "/drivers/ajax.php"
                + "?p=livescreen"
                + "&track=" + encode(trackId)
                + "&target=updaterace";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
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

                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString(
                        StandardCharsets.UTF_8
                )
        );

        System.out.println(
                "HTTP Status: "
                        + response.statusCode()
        );

        String contentType = response.headers()
                .firstValue("Content-Type")
                .orElse("");

        System.out.println(
                "Content-Type: "
                        + contentType
        );

        String responseBody = response.body();

        System.out.println(
                "Response length: "
                        + responseBody.length()
        );

        if (response.statusCode() != 200) {

            throw new IllegalStateException(
                    "Kart-Timer request failed."
            );
        }

        if (!contentType.toLowerCase(Locale.ROOT)
                .contains("application/json")) {

            throw new IllegalStateException(
                    "Server did not return JSON."
            );
        }

        responseBody = normalizeResponseBody(
                responseBody
        );

        if (responseBody.isBlank()) {

            throw new IllegalStateException(
                    "Empty response body."
            );
        }

        JsonNode json;

        try {

            json = mapper.readTree(responseBody);

        } catch (Exception exception) {

            System.err.println(
                    "JSON PARSING FAILED"
            );

            System.err.println(
                    "Response starts with JSON object: "
                            + responseBody.startsWith("{")
            );

            System.err.println(
                    "Response appears to contain HTML: "
                            + responseBody.startsWith("<")
            );

            throw exception;
        }

        if (json == null
                || !json.isObject()
                || !json.path("headinfo").isObject()
                || !json.path("results").isArray()) {

            throw new IllegalStateException(
                    "Unexpected Kart-Timer response structure."
            );
        }

        System.out.println(
                "JSON parsed successfully."
        );

        return json;
    }

    private static String normalizeResponseBody(
            String responseBody
    ) {

        String normalized = responseBody.strip();

        if (normalized.startsWith("\uFEFF")) {

            normalized = normalized.substring(1);

            System.out.println(
                    "UTF-8 BOM detected and removed."
            );
        }

        return normalized.strip();
    }

    private static void processRaceData(JsonNode response) {

        JsonNode headInfo = response.path("headinfo");

        JsonNode results = response.path("results");

        System.out.println("------------------------------");
        System.out.println("LIVE TIMING UPDATE");
        System.out.println("------------------------------");

        System.out.println(
                "Race ID: "
                        + headInfo.path("id").asText("-")
        );

        System.out.println(
                "Race Number: "
                        + headInfo.path("number").asText("-")
        );

        System.out.println(
                "Race Mode: "
                        + headInfo.path("mode").asText("-")
        );

        System.out.println(
                "Race Duration: "
                        + headInfo.path("len").asText("-")
        );

        System.out.println(
                "Race Time: "
                        + headInfo.path("time").asText("-")
        );

        System.out.println(
                "Race State: "
                        + headInfo.path("state").asText("-")
        );

        System.out.println(
                "Race Progress: "
                        + headInfo.path("percent").asText("-")
                        + "%"
        );

        System.out.println(
                "Drivers: "
                        + results.size()
        );

        if (results.isEmpty()) {

            System.out.println(
                    "No driver data available."
            );

            String message = response.path("message")
                    .path("noDrivers")
                    .asText("");

            if (!message.isBlank()) {

                System.out.println(
                        "Server Message: "
                                + message
                );
            }
        }

        System.out.println();

        System.out.println("Full Live Data JSON:");

        System.out.println(
                response.toPrettyString()
        );

        System.out.println();
    }

    private static String buildPageUrl(String trackId) {

        return BASE_URL
                + "/drivers/?p=livescreen&track="
                + encode(trackId);
    }

    private static String encode(String value) {

        return URLEncoder.encode(
                value,
                StandardCharsets.UTF_8
        );
    }
}