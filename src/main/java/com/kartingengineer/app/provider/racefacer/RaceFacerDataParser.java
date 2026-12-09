package com.kartingengineer.app.provider.racefacer;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

@Component
public class RaceFacerDataParser {

    private final JsonMapper jsonMapper;

    public RaceFacerDataParser(JsonMapper jsonMapper) {

        this.jsonMapper = jsonMapper;
    }

    public TrackSettings parseSettings(String json) {

        JsonNode data = readData(json);

        return new TrackSettings(

                readText(data, "track_name"),

                readText(data, "track_location"),

                readInteger(data, "track_length"),

                readInteger(data, "number_of_sectors"),

                readBoolean(data, "has_endurances")
        );
    }

    public InitialLiveData parseLiveData(String json) {

        JsonNode data = readData(json);

        Long remainingSeconds =
                readLong(data, "time_left_in_seconds");

        Long remainingMillis = null;

        if (remainingSeconds != null
                && remainingSeconds <= Long.MAX_VALUE / 1000L) {

            remainingMillis = remainingSeconds * 1000L;
        }

        Long serverTimestamp =
                readLong(data, "timestamp_socket");

        Instant serverTime = null;

        if (serverTimestamp != null) {

            try {

                serverTime =
                        Instant.ofEpochSecond(serverTimestamp);

            } catch (RuntimeException ignored) {

            }
        }

        return new InitialLiveData(
                remainingMillis,
                serverTime
        );
    }

    private JsonNode readData(String json) {

        JsonNode root = jsonMapper.readTree(json);

        if (root == null || !root.isObject()) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer response"
            );
        }

        JsonNode data = root.get("data");

        if (data == null || !data.isObject()) {

            throw new IllegalArgumentException(
                    "RaceFacer data object is missing"
            );
        }

        return data;
    }

    private String readText(
            JsonNode node,
            String fieldName) {

        JsonNode value = node.get(fieldName);

        if (value == null || value.isNull()
                || !value.isValueNode()) {

            return null;
        }

        String text = value.asText().trim();

        return text.isEmpty() ? null : text;
    }

    private Long readLong(
            JsonNode node,
            String fieldName) {

        String text = readText(node, fieldName);

        if (text == null) {

            return null;
        }

        try {

            long value = Long.parseLong(text);

            return value >= 0 ? value : null;

        } catch (NumberFormatException exception) {

            return null;
        }
    }

    private Integer readInteger(
            JsonNode node,
            String fieldName) {

        Long value = readLong(node, fieldName);

        if (value == null
                || value > Integer.MAX_VALUE) {

            return null;
        }

        return value.intValue();
    }

    private Boolean readBoolean(
            JsonNode node,
            String fieldName) {

        JsonNode value = node.get(fieldName);

        if (value == null || !value.isBoolean()) {

            return null;
        }

        return value.asBoolean();
    }

    public record TrackSettings(

            String trackName,

            String trackLocation,

            Integer trackLengthMeters,

            Integer numberOfSectors,

            Boolean hasEndurances

    ) {
    }

    public record InitialLiveData(

            Long remainingTimeMillis,

            Instant serverTime

    ) {
    }
}