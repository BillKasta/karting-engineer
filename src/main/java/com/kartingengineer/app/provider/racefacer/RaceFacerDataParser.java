package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.*;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.*;

@Component
public class RaceFacerDataParser {

    private final JsonMapper jsonMapper;

    public RaceFacerDataParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    // ==================================================
    // TRACK SETTINGS
    // ==================================================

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

    // ==================================================
    // INITIAL LIVE DATA
    // ==================================================

    public InitialLiveData parseLiveData(String json) {

        JsonNode data = readData(json);

        Long remainingMillis = secondsToMillis(
                readLong(data, "time_left_in_seconds")
        );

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

    // ==================================================
    // PROVIDER TIMESTAMPS
    // ==================================================

    public ProviderTimestamps parseTimestamps(String json) {

        JsonNode data = readData(json);

        return new ProviderTimestamps(
                readTimestamp(data, "timestamp"),
                readTimestamp(data, "timestamp_socket")
        );
    }

    private Instant readTimestamp(
            JsonNode data,
            String fieldName) {

        Long seconds = readPositiveLong(
                data,
                fieldName
        );

        if (seconds == null) {
            return null;
        }

        try {

            return Instant.ofEpochSecond(seconds);

        } catch (RuntimeException exception) {

            return null;
        }
    }

    // ==================================================
    // SNAPSHOT FINGERPRINT
    // ==================================================

    public String createFingerprint(
            LiveRaceSnapshot snapshot) {

        Objects.requireNonNull(snapshot);

        List<LiveTimingEntry> entries =
                new ArrayList<>(snapshot.entries());

        entries.sort(
                Comparator.comparing(
                        LiveTimingEntry::participantId
                )
        );

        /*
         * Only normalized race data is included.
         *
         * Reception timestamps and socket timestamps
         * must not affect duplicate detection.
         */

        return jsonMapper.writeValueAsString(
                Arrays.asList(
                        snapshot.providerType(),
                        snapshot.sessionId(),
                        snapshot.sessionName(),
                        snapshot.sessionType(),
                        snapshot.sessionStatus(),
                        snapshot.durationMillis(),
                        snapshot.elapsedTimeMillis(),
                        snapshot.remainingTimeMillis(),
                        snapshot.remainingLaps(),
                        entries
                )
        );
    }

    // ==================================================
    // LIVE RACE SNAPSHOT
    // ==================================================

    public Optional<LiveRaceSnapshot> parse(String json) {

        return parse(json, Instant.now());
    }

    public Optional<LiveRaceSnapshot> parse(
            String json,
            Instant receivedAt) {

        if (json == null
                || json.isBlank()
                || receivedAt == null) {

            return Optional.empty();
        }

        JsonNode data = readData(json);

        JsonNode runs = data.get("runs");

        if (runs == null
                || !runs.isArray()
                || runs.isEmpty()) {

            return Optional.empty();
        }

        List<LiveTimingEntry> entries =
                new ArrayList<>();

        Set<String> participantIds =
                new HashSet<>();

        for (JsonNode run : runs) {

            LiveTimingEntry entry =
                    parseParticipant(run);

            if (!participantIds.add(
                    entry.participantId()
            )) {

                throw new IllegalArgumentException(
                        "Duplicate RaceFacer participant ID"
                );
            }

            entries.add(entry);
        }

        String sessionName =
                readText(data, "event_name");

        LiveSessionType sessionType =
                parseSessionType(data);

        LiveSessionStatus sessionStatus =
                parseSessionStatus(data);

        Long remainingMillis =
                secondsToMillis(
                        readLong(
                                data,
                                "time_left_in_seconds"
                        )
                );

        return Optional.of(
                new LiveRaceSnapshot(
                        TimingProviderType.RACEFACER,
                        null,
                        sessionName,
                        sessionType,
                        sessionStatus,
                        null,
                        null,
                        remainingMillis,
                        null,
                        receivedAt,
                        entries
                )
        );
    }

    // ==================================================
    // PARTICIPANT PARSING
    // ==================================================

    private LiveTimingEntry parseParticipant(
            JsonNode run) {

        if (run == null || !run.isObject()) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer participant"
            );
        }

        String participantId =
                readText(run, "id");

        if (participantId == null) {

            throw new IllegalArgumentException(
                    "RaceFacer participant ID is missing"
            );
        }

        String teamName =
                readText(run, "team");

        String driverName =
                readText(run, "name");

        Integer position =
                readPositiveInteger(run, "pos");

        Integer kartNumber =
                readPositiveInteger(run, "kart_number");

        Integer totalLaps =
                readInteger(run, "total_laps");

        Long lastLapMillis =
                readPositiveLong(run, "last_time_raw");

        Long bestLapMillis =
                readPositiveLong(run, "best_time_raw");

        LiveTimingGap gap =
                parseGap(
                        readText(run, "gap"),
                        null
                );

        LiveTimingGap interval =
                parseGap(
                        readText(run, "int"),
                        readLong(run, "int_raw")
                );

        Boolean inPit =
                readBoolean(run, "in_pit");

        return new LiveTimingEntry(
                participantId,
                teamName,
                driverName,
                position,
                kartNumber,
                totalLaps,
                lastLapMillis,
                bestLapMillis,
                gap,
                interval,
                inPit,
                null
        );
    }

    // ==================================================
    // SESSION TYPE
    // ==================================================

    private LiveSessionType parseSessionType(
            JsonNode data) {

        Boolean endurance =
                readBoolean(data, "is_endurance");

        if (Boolean.TRUE.equals(endurance)) {
            return LiveSessionType.ENDURANCE;
        }

        return LiveSessionType.UNKNOWN;
    }

    // ==================================================
    // SESSION STATUS
    // ==================================================

    private LiveSessionStatus parseSessionStatus(
            JsonNode data) {

        Boolean finished =
                readBoolean(data, "is_finished_results");

        if (Boolean.TRUE.equals(finished)) {
            return LiveSessionStatus.FINISHED;
        }

        String status =
                readText(data, "status_string");

        if (status == null) {
            return LiveSessionStatus.UNKNOWN;
        }

        return switch (
                status.toLowerCase(Locale.ROOT)
                ) {

            case "in_progress" ->
                    LiveSessionStatus.RUNNING;

            case "finished" ->
                    LiveSessionStatus.FINISHED;

            case "paused" ->
                    LiveSessionStatus.PAUSED;

            case "waiting" ->
                    LiveSessionStatus.WAITING;

            default ->
                    LiveSessionStatus.UNKNOWN;
        };
    }

    // ==================================================
    // GAP AND INTERVAL
    // ==================================================

    private LiveTimingGap parseGap(
            String displayText,
            Long milliseconds) {

        if (displayText != null
                && displayText.equals("-")) {

            displayText = null;
        }

        return new LiveTimingGap(
                milliseconds,
                null,
                displayText
        );
    }

    // ==================================================
    // JSON VALIDATION
    // ==================================================

    private JsonNode readData(String json) {

        JsonNode root =
                jsonMapper.readTree(json);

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

    // ==================================================
    // TEXT VALUES
    // ==================================================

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

        return text.isEmpty() ? null : text;
    }

    // ==================================================
    // LONG VALUES
    // ==================================================

    private Long readLong(
            JsonNode node,
            String fieldName) {

        String text =
                readText(node, fieldName);

        if (text == null) {
            return null;
        }

        try {

            long value =
                    Long.parseLong(text);

            return value >= 0 ? value : null;

        } catch (NumberFormatException exception) {

            return null;
        }
    }

    private Long readPositiveLong(
            JsonNode node,
            String fieldName) {

        Long value =
                readLong(node, fieldName);

        return value != null && value > 0
                ? value
                : null;
    }

    // ==================================================
    // INTEGER VALUES
    // ==================================================

    private Integer readInteger(
            JsonNode node,
            String fieldName) {

        Long value =
                readLong(node, fieldName);

        if (value == null
                || value > Integer.MAX_VALUE) {

            return null;
        }

        return value.intValue();
    }

    private Integer readPositiveInteger(
            JsonNode node,
            String fieldName) {

        Integer value =
                readInteger(node, fieldName);

        return value != null && value > 0
                ? value
                : null;
    }

    // ==================================================
    // BOOLEAN VALUES
    // ==================================================

    private Boolean readBoolean(
            JsonNode node,
            String fieldName) {

        JsonNode value = node.get(fieldName);

        if (value == null
                || !value.isBoolean()) {

            return null;
        }

        return value.asBoolean();
    }

    // ==================================================
    // TIME CONVERSION
    // ==================================================

    private Long secondsToMillis(Long seconds) {

        if (seconds == null
                || seconds < 0
                || seconds > Long.MAX_VALUE / 1000L) {

            return null;
        }

        return seconds * 1000L;
    }

    // ==================================================
    // RECORDS
    // ==================================================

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

    public record ProviderTimestamps(
            Instant dataTimestamp,
            Instant socketTimestamp
    ) {
    }
}