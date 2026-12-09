package com.kartingengineer.app.provider;

import com.kartingengineer.app.provider.common.DetectedTimingProvider;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component
public class TimingProviderDetector {

    private static final String PIXELCOM_HOST =
            "livetiming.pixelcom.io";

    private static final String RACEFACER_HOST =
            "live.racefacer.com";

    private static final String KART_TIMER_HOST =
            "kart-timer.com";

    private static final int MAX_URL_LENGTH = 4096;

    public DetectedTimingProvider detect(String liveTimingUrl) {

        URI uri = validateUri(liveTimingUrl);

        String host = uri.getHost()
                .toLowerCase(Locale.ROOT);

        return switch (host) {

            case PIXELCOM_HOST ->
                    detectPixelcom(uri);

            case RACEFACER_HOST ->
                    detectRaceFacer(uri);

            case KART_TIMER_HOST ->
                    detectKartTimer(uri);

            default ->
                    throw new IllegalArgumentException(
                            "Unsupported live timing provider"
                    );
        };
    }

    private URI validateUri(String liveTimingUrl) {

        if (liveTimingUrl == null
                || liveTimingUrl.isBlank()) {

            throw new IllegalArgumentException(
                    "Live timing URL is required"
            );
        }

        if (liveTimingUrl.length() > MAX_URL_LENGTH) {

            throw new IllegalArgumentException(
                    "Live timing URL is too long"
            );
        }

        URI uri;

        try {

            uri = URI.create(liveTimingUrl.trim());

        } catch (IllegalArgumentException exception) {

            throw new IllegalArgumentException(
                    "Invalid live timing URL"
            );
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())) {

            throw new IllegalArgumentException(
                    "Only HTTPS URLs are supported"
            );
        }

        if (uri.getHost() == null) {

            throw new IllegalArgumentException(
                    "URL host is missing"
            );
        }

        if (uri.getUserInfo() != null) {

            throw new IllegalArgumentException(
                    "URL must not contain credentials"
            );
        }

        if (uri.getPort() != -1
                && uri.getPort() != 443) {

            throw new IllegalArgumentException(
                    "Unsupported URL port"
            );
        }

        if (uri.getFragment() != null) {

            throw new IllegalArgumentException(
                    "URL fragments are not supported"
            );
        }

        return uri;
    }

    private DetectedTimingProvider detectPixelcom(
            URI uri) {

        String path = uri.getRawPath();

        if (!"/livetiming".equals(path)
                && !"/livetiming/".equals(path)) {

            throw new IllegalArgumentException(
                    "Invalid Pixelcom live timing path"
            );
        }

        Map<String, String> parameters =
                parseQueryParameters(uri);

        String token = parameters.get("token");

        if (token == null
                || token.isBlank()
                || !token.matches("[a-zA-Z0-9_-]{1,512}")) {

            throw new IllegalArgumentException(
                    "Invalid or missing Pixelcom token"
            );
        }

        return new DetectedTimingProvider(
                TimingProviderType.PIXELCOM,
                uri,
                token
        );
    }

    private DetectedTimingProvider detectRaceFacer(
            URI uri) {

        String path = uri.getRawPath();

        if (path == null
                || !path.matches("/[a-zA-Z0-9_-]+/?")) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer track path"
            );
        }

        String slug = path.substring(1);

        if (slug.endsWith("/")) {

            slug = slug.substring(
                    0,
                    slug.length() - 1
            );
        }

        return new DetectedTimingProvider(
                TimingProviderType.RACEFACER,
                uri,
                slug
        );
    }

    private DetectedTimingProvider detectKartTimer(
            URI uri) {

        String path = uri.getRawPath();

        if (!"/drivers".equals(path)
                && !"/drivers/".equals(path)) {

            throw new IllegalArgumentException(
                    "Invalid Kart-Timer live timing path"
            );
        }

        Map<String, String> parameters =
                parseQueryParameters(uri);

        String page = parameters.get("p");

        if (!"livescreen".equals(page)) {

            throw new IllegalArgumentException(
                    "Kart-Timer URL must reference livescreen"
            );
        }

        String trackId = parameters.get("track");

        if (trackId == null
                || !trackId.matches("[0-9]{1,10}")
                || trackId.matches("0+")) {

            throw new IllegalArgumentException(
                    "Invalid or missing Kart-Timer track ID"
            );
        }

        return new DetectedTimingProvider(
                TimingProviderType.KART_TIMER,
                uri,
                trackId
        );
    }

    private Map<String, String> parseQueryParameters(
            URI uri) {

        Map<String, String> parameters =
                new HashMap<>();

        String query = uri.getRawQuery();

        if (query == null || query.isBlank()) {

            return parameters;
        }

        for (String parameter : query.split("&")) {

            String[] parts =
                    parameter.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0],
                    StandardCharsets.UTF_8
            );

            String value = parts.length == 2

                    ? URLDecoder.decode(
                    parts[1],
                    StandardCharsets.UTF_8
            )

                    : "";

            if (parameters.containsKey(key)) {

                throw new IllegalArgumentException(
                        "Duplicate URL parameter"
                );
            }

            parameters.put(key, value);
        }

        return parameters;
    }
}