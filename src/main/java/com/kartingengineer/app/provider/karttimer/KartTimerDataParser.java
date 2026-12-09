package com.kartingengineer.app.provider.karttimer;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

@Component
public class KartTimerDataParser {

    private final JsonMapper jsonMapper;

    public KartTimerDataParser(JsonMapper jsonMapper) {

        this.jsonMapper = jsonMapper;
    }

    public RaceInformation parse(String responseBody) {

        String normalizedBody =
                normalizeResponseBody(responseBody);

        JsonNode root =
                jsonMapper.readTree(normalizedBody);

        if (root == null || !root.isObject()) {

            throw new IllegalArgumentException(
                    "Invalid Kart-Timer response"
            );
        }

        JsonNode headinfo =
                root.get("headinfo");

        JsonNode results =
                root.get("results");

        if (headinfo == null || !headinfo.isObject()) {

            throw new IllegalArgumentException(
                    "Kart-Timer headinfo object is missing"
            );
        }

        if (results == null || !results.isArray()) {

            throw new IllegalArgumentException(
                    "Kart-Timer results array is missing"
            );
        }

        JsonNode message =
                root.path("message");

        return new RaceInformation(

                readText(headinfo, "id"),

                readText(headinfo, "number"),

                readText(headinfo, "mode"),

                readText(headinfo, "len"),

                readText(headinfo, "time"),

                readPercentage(headinfo),

                readText(headinfo, "state"),

                results.size(),

                readText(message, "noDrivers"),

                Instant.now()
        );
    }

    public String normalizeResponseBody(
            String responseBody) {

        if (responseBody == null) {

            throw new IllegalArgumentException(
                    "Kart-Timer response is missing"
            );
        }

        String normalized =
                responseBody.strip();

        if (normalized.startsWith("\uFEFF")) {

            normalized = normalized.substring(1);
        }

        normalized = normalized.strip();

        if (normalized.isEmpty()) {

            throw new IllegalArgumentException(
                    "Kart-Timer response is empty"
            );
        }

        return normalized;
    }

    private String readText(
            JsonNode node,
            String fieldName) {

        JsonNode value =
                node.get(fieldName);

        if (value == null
                || value.isNull()
                || !value.isValueNode()) {

            return null;
        }

        String text =
                value.asText().trim();

        return text.isEmpty() ? null : text;
    }

    private Integer readPercentage(
            JsonNode node) {

        String text =
                readText(node, "percent");

        if (text == null) {

            return null;
        }

        try {

            int percentage =
                    Integer.parseInt(text);

            if (percentage < 0
                    || percentage > 100) {

                return null;
            }

            return percentage;

        } catch (NumberFormatException exception) {

            return null;
        }
    }

    public record RaceInformation(

            String sessionId,

            String sessionNumber,

            String mode,

            String lengthText,

            String timeText,

            Integer percentage,

            String state,

            int participantCount,

            String noDriversMessage,

            Instant receivedAt

    ) {

        public boolean hasParticipants() {

            return participantCount > 0;
        }
    }
}