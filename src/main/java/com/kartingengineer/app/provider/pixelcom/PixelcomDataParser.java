package com.kartingengineer.app.provider.pixelcom;

import com.kartingengineer.app.provider.common.*;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PixelcomDataParser {

    private static final Pattern LAP_GAP_PATTERN =
            Pattern.compile(
                    "^\\+?(\\d{1,9})\\s*(?:L|LAP|LAPS)$",
                    Pattern.CASE_INSENSITIVE
            );

    private final JsonMapper jsonMapper;

    public PixelcomDataParser(JsonMapper jsonMapper) {

        this.jsonMapper = jsonMapper;
    }

    public Optional<LiveRaceSnapshot> parse(String json) {

        JsonNode root = jsonMapper.readTree(json);

        if (root == null || !root.isObject()) {

            return Optional.empty();
        }

        String header = readText(root, "Header");

        if (!"aa58005".equals(header)) {

            return Optional.empty();
        }

        JsonNode driverList = root.get("DriverList");

        if (driverList == null || !driverList.isArray()) {

            return Optional.empty();
        }

        String sessionName =
                readText(root, "RaceName");

        Long elapsedTime =
                readNonNegativeLong(root, "ElapsedTime");

        Long remainingTime =
                readNonNegativeLong(root, "RemainingTime");

        Long duration = null;

        if (elapsedTime != null && remainingTime != null
                && elapsedTime <= Long.MAX_VALUE - remainingTime) {

            duration = elapsedTime + remainingTime;
        }

        Integer remainingLaps =
                readNonNegativeInteger(root, "RemainingLaps");

        List<LiveTimingEntry> entries =
                new ArrayList<>();

        for (JsonNode driver : driverList) {

            entries.add(parseDriver(driver));
        }

        LiveRaceSnapshot snapshot =
                new LiveRaceSnapshot(

                        TimingProviderType.PIXELCOM,

                        null,

                        sessionName,

                        LiveSessionType.UNKNOWN,

                        LiveSessionStatus.UNKNOWN,

                        duration,

                        elapsedTime,

                        remainingTime,

                        remainingLaps,

                        Instant.now(),

                        entries
                );

        return Optional.of(snapshot);
    }

    private LiveTimingEntry parseDriver(
            JsonNode driver) {

        String participantId =
                readText(driver, "IK");

        if (participantId == null) {

            throw new IllegalArgumentException(
                    "Pixelcom participant identifier is missing"
            );
        }

        String participantName =
                readText(driver, "DN");

        Integer position =
                readNonNegativeInteger(driver, "P");

        if (position != null && position == 0) {

            position = null;
        }

        Integer kartNumber =
                readNonNegativeInteger(driver, "KN");

        Integer totalLaps =
                readNonNegativeInteger(driver, "L");

        Long lastLapMillis =
                PixelcomTimeParser.parseLapMillis(
                        readText(driver, "LT")
                );

        Long bestLapMillis =
                PixelcomTimeParser.parseLapMillis(
                        readText(driver, "BT")
                );

        LiveTimingGap gap =
                parseGap(readText(driver, "G"));

        LiveTimingGap interval =
                parseGap(readText(driver, "D"));

        return new LiveTimingEntry(

                participantId,

                participantName,

                null,

                position,

                kartNumber,

                totalLaps,

                lastLapMillis,

                bestLapMillis,

                gap,

                interval,

                null,

                null
        );
    }

    private LiveTimingGap parseGap(String value) {

        if (value == null
                || value.isBlank()
                || "-".equals(value)) {

            return LiveTimingGap.unknown();
        }

        Long milliseconds =
                PixelcomTimeParser.parseMillis(value);

        if (milliseconds != null) {

            return new LiveTimingGap(
                    milliseconds,
                    null,
                    value
            );
        }

        Matcher matcher =
                LAP_GAP_PATTERN.matcher(value.trim());

        if (matcher.matches()) {

            int laps =
                    Integer.parseInt(matcher.group(1));

            return new LiveTimingGap(
                    null,
                    laps,
                    value
            );
        }

        return LiveTimingGap.fromDisplayText(value);
    }

    private String readText(
            JsonNode node,
            String fieldName) {

        JsonNode value = node.get(fieldName);

        if (value == null
                || value.isNull()
                || !value.isValueNode()) {

            return null;
        }

        String text = value.asText().trim();

        if (text.isEmpty()) {

            return null;
        }

        return text;
    }

    private Long readNonNegativeLong(
            JsonNode node,
            String fieldName) {

        String value = readText(node, fieldName);

        if (value == null) {

            return null;
        }

        try {

            long number = Long.parseLong(value);

            return number >= 0 ? number : null;

        } catch (NumberFormatException exception) {

            return null;
        }
    }

    private Integer readNonNegativeInteger(
            JsonNode node,
            String fieldName) {

        Long number =
                readNonNegativeLong(node, fieldName);

        if (number == null
                || number > Integer.MAX_VALUE) {

            return null;
        }

        return number.intValue();
    }
}