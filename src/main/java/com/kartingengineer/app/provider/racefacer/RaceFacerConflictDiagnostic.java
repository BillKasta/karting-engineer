package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.provider.common.LiveRaceSnapshot;
import com.kartingengineer.app.provider.common.LiveTimingEntry;

import io.socket.client.IO;
import io.socket.client.Socket;

import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;

import java.time.Duration;
import java.time.Instant;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Scanner;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class RaceFacerConflictDiagnostic {

    private static final String BASE_URL =
            "https://live.racefacer.com";

    private static final String SOCKET_URL =
            "https://live.racefacer.com:3123";

    private static final int OBSERVATION_SECONDS = 300;

    private static final int MAX_EVENT_LENGTH = 2_000_000;

    private final RaceFacerDataParser parser =
            new RaceFacerDataParser(
                    JsonMapper.builder().build()
            );

    private DiagnosticSnapshot previous;

    private DiagnosticSnapshot timestampBaseline;

    private long totalUpdates;

    private long newerUpdates;

    private long duplicateUpdates;

    private long conflictingUpdates;

    private long olderUpdates;

    private long missingTimestampUpdates;

    private long invalidUpdates;

    // ==================================================
    // MAIN
    // ==================================================

    public static void main(String[] args)
            throws Exception {

        Scanner scanner = new Scanner(System.in);

        System.out.println(
                "======================================"
        );

        System.out.println(
                "RACEFACER SAME TIMESTAMP DIAGNOSTIC"
        );

        System.out.println(
                "======================================"
        );

        System.out.println(
                "Enter RaceFacer Live Timing URL:"
        );

        String url = scanner.nextLine().trim();

        String slug = extractSlug(url);

        RaceFacerConflictDiagnostic diagnostic =
                new RaceFacerConflictDiagnostic();

        diagnostic.run(slug);
    }

    // ==================================================
    // DIAGNOSTIC EXECUTION
    // ==================================================

    private void run(String slug)
            throws Exception {

        System.out.println(
                "Track slug: " + slug
        );

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        String initialUrl = BASE_URL
                + "/ajax/live-data?slug="
                + URLEncoder.encode(
                slug,
                StandardCharsets.UTF_8
        );

        HttpRequest request =
                HttpRequest.newBuilder(
                                URI.create(initialUrl)
                        )
                        .timeout(Duration.ofSeconds(15))
                        .header(
                                "Accept",
                                "application/json"
                        )
                        .GET()
                        .build();

        HttpResponse<String> response =
                client.send(
                        request,
                        HttpResponse.BodyHandlers.ofString(
                                StandardCharsets.UTF_8
                        )
                );

        Instant receivedAt = Instant.now();

        System.out.println(
                "HTTP status: " + response.statusCode()
        );

        if (response.statusCode() != 200) {

            throw new IllegalStateException(
                    "Initial RaceFacer request failed"
            );
        }

        processUpdate(
                response.body(),
                receivedAt,
                "INITIAL HTTP"
        );

        IO.Options options = new IO.Options();

        options.path = "/socket.io/";

        options.reconnection = false;

        options.forceNew = true;

        options.timeout = 15_000;

        Socket socket = IO.socket(
                URI.create(SOCKET_URL),
                options
        );

        CountDownLatch finished =
                new CountDownLatch(1);

        socket.on(
                Socket.EVENT_CONNECT,
                arguments -> {

                    System.out.println(
                            "SOCKET CONNECTED: "
                                    + Instant.now()
                    );

                    socket.emit("join", slug);

                    System.out.println(
                            "Join event sent for: "
                                    + slug
                    );
                }
        );

        socket.on(
                Socket.EVENT_CONNECT_ERROR,
                arguments -> {

                    System.out.println(
                            "SOCKET CONNECTION ERROR"
                    );

                    finished.countDown();
                }
        );

        socket.on(
                Socket.EVENT_DISCONNECT,
                arguments -> {

                    System.out.println(
                            "SOCKET DISCONNECTED"
                    );

                    finished.countDown();
                }
        );

        socket.onAnyIncoming(arguments -> {

            Instant eventReceivedAt =
                    Instant.now();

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

            processUpdate(
                    payload.toString(),
                    eventReceivedAt,
                    "SOCKET"
            );
        });

        try {

            socket.connect();

            System.out.println(
                    "Collecting data for "
                            + OBSERVATION_SECONDS
                            + " seconds..."
            );

            finished.await(
                    OBSERVATION_SECONDS,
                    TimeUnit.SECONDS
            );

        } finally {

            socket.offAnyIncoming();

            socket.off();

            socket.disconnect();

            printSummary();
        }
    }

    // ==================================================
    // UPDATE PROCESSING
    // ==================================================

    private synchronized void processUpdate(
            String json,
            Instant receivedAt,
            String source) {

        if (json == null
                || json.isBlank()
                || json.length() > MAX_EVENT_LENGTH) {

            invalidUpdates++;

            return;
        }

        try {

            RaceFacerDataParser.ProviderTimestamps timestamps =
                    parser.parseTimestamps(json);

            Optional<LiveRaceSnapshot> parsed =
                    parser.parse(
                            json,
                            receivedAt
                    );

            if (parsed.isEmpty()) {

                System.out.println(
                        "No participant data available"
                );

                return;
            }

            LiveRaceSnapshot snapshot =
                    parsed.get();

            String fingerprint =
                    parser.createFingerprint(snapshot);

            DiagnosticSnapshot current =
                    new DiagnosticSnapshot(
                            snapshot,
                            timestamps.dataTimestamp(),
                            timestamps.socketTimestamp(),
                            receivedAt,
                            fingerprint
                    );

            totalUpdates++;

            if (current.dataTimestamp() == null) {

                missingTimestampUpdates++;

                System.out.println(
                        "UPDATE #" + totalUpdates
                                + " — MISSING_TIMESTAMP"
                );

                return;
            }

            printUpdateHeader(
                    current,
                    source
            );

            if (timestampBaseline == null) {

                System.out.println(
                        "Result: FIRST_UPDATE"
                );

                timestampBaseline = current;

                previous = current;

                return;
            }

            int timestampOrder =
                    current.dataTimestamp()
                            .compareTo(
                                    timestampBaseline
                                            .dataTimestamp()
                            );

            if (timestampOrder > 0) {

                newerUpdates++;

                System.out.println(
                        "Result: NEWER_TIMESTAMP"
                );

                timestampBaseline = current;

                previous = current;

                return;
            }

            if (timestampOrder < 0) {

                olderUpdates++;

                System.out.println(
                        "Result: OLDER_TIMESTAMP"
                );

                return;
            }

            if (Objects.equals(
                    timestampBaseline.fingerprint(),
                    current.fingerprint()
            )) {

                duplicateUpdates++;

                System.out.println(
                        "Result: DUPLICATE"
                );

                previous = current;

                return;
            }

            conflictingUpdates++;

            System.out.println(
                    "Result: SAME_TIMESTAMP_CONFLICT"
            );

            System.out.println(
                    "Conflict number: "
                            + conflictingUpdates
            );

            System.out.println(
                    "--------------------------------------"
            );

            System.out.println(
                    "CHANGES RELATIVE TO FIRST SNAPSHOT"
            );

            System.out.println(
                    "--------------------------------------"
            );

            compareSnapshots(
                    timestampBaseline.snapshot(),
                    current.snapshot()
            );

            if (previous != null

                    && previous.dataTimestamp().equals(
                    current.dataTimestamp()
            )

                    && previous != timestampBaseline) {

                System.out.println(
                        "--------------------------------------"
                );

                System.out.println(
                        "CHANGES RELATIVE TO PREVIOUS UPDATE"
                );

                System.out.println(
                        "--------------------------------------"
                );

                compareSnapshots(
                        previous.snapshot(),
                        current.snapshot()
                );
            }

            previous = current;

        } catch (RuntimeException exception) {

            invalidUpdates++;

            System.out.println(
                    "INVALID UPDATE: "
                            + exception.getClass()
                            .getSimpleName()
            );
        }
    }

    // ==================================================
    // UPDATE HEADER
    // ==================================================

    private void printUpdateHeader(
            DiagnosticSnapshot current,
            String source) {

        System.out.println();

        System.out.println(
                "======================================"
        );

        System.out.println(
                "UPDATE #" + totalUpdates
        );

        System.out.println(
                "Source: " + source
        );

        System.out.println(
                "Session: "
                        + current.snapshot().sessionName()
        );

        System.out.println(
                "Participants: "
                        + current.snapshot().entries().size()
        );

        System.out.println(
                "Data timestamp: "
                        + current.dataTimestamp()
        );

        System.out.println(
                "Socket timestamp: "
                        + current.socketTimestamp()
        );

        System.out.println(
                "Received at: "
                        + current.receivedAt()
        );

        System.out.println(
                "Data age: "
                        + Duration.between(
                        current.dataTimestamp(),
                        current.receivedAt()
                ).toMillis()
                        + " ms"
        );

        if (previous != null) {

            System.out.println(
                    "Time since previous reception: "
                            + Duration.between(
                            previous.receivedAt(),
                            current.receivedAt()
                    ).toMillis()
                            + " ms"
            );

            System.out.println(
                    "Previous data timestamp: "
                            + previous.dataTimestamp()
            );

            System.out.println(
                    "Previous socket timestamp: "
                            + previous.socketTimestamp()
            );
        }

        System.out.println(
                "======================================"
        );
    }

    // ==================================================
    // SNAPSHOT COMPARISON
    // ==================================================

    private void compareSnapshots(
            LiveRaceSnapshot before,
            LiveRaceSnapshot after) {

        int changes = 0;

        changes += printChange(
                "Session name",
                before.sessionName(),
                after.sessionName()
        );

        changes += printChange(
                "Session status",
                before.sessionStatus(),
                after.sessionStatus()
        );

        changes += printChange(
                "Session type",
                before.sessionType(),
                after.sessionType()
        );

        changes += printChange(
                "Duration millis",
                before.durationMillis(),
                after.durationMillis()
        );

        changes += printChange(
                "Elapsed millis",
                before.elapsedTimeMillis(),
                after.elapsedTimeMillis()
        );

        changes += printChange(
                "Remaining millis",
                before.remainingTimeMillis(),
                after.remainingTimeMillis()
        );

        changes += printChange(
                "Remaining laps",
                before.remainingLaps(),
                after.remainingLaps()
        );

        Map<String, LiveTimingEntry> previousEntries =
                indexParticipants(before);

        Map<String, LiveTimingEntry> currentEntries =
                indexParticipants(after);

        for (LiveTimingEntry entry :
                after.entries()) {

            LiveTimingEntry oldEntry =
                    previousEntries.get(
                            entry.participantId()
                    );

            if (oldEntry == null) {

                System.out.println(
                        "PARTICIPANT ADDED: "
                                + entry.participantId()
                                + " / "
                                + entry.teamName()
                );

                changes++;

                continue;
            }

            changes += compareParticipants(
                    oldEntry,
                    entry
            );
        }

        for (LiveTimingEntry entry :
                before.entries()) {

            if (!currentEntries.containsKey(
                    entry.participantId()
            )) {

                System.out.println(
                        "PARTICIPANT REMOVED: "
                                + entry.participantId()
                                + " / "
                                + entry.teamName()
                );

                changes++;
            }
        }

        System.out.println(
                "Total changed fields: "
                        + changes
        );
    }

    // ==================================================
    // PARTICIPANT COMPARISON
    // ==================================================

    private int compareParticipants(
            LiveTimingEntry before,
            LiveTimingEntry after) {

        int changes = 0;

        String prefix =
                "[" + after.participantId()
                        + " / " + after.teamName()
                        + "] ";

        changes += printChange(
                prefix + "Team name",
                before.teamName(),
                after.teamName()
        );

        changes += printChange(
                prefix + "Driver name",
                before.driverName(),
                after.driverName()
        );

        changes += printChange(
                prefix + "Position",
                before.position(),
                after.position()
        );

        changes += printChange(
                prefix + "Kart number",
                before.kartNumber(),
                after.kartNumber()
        );

        changes += printChange(
                prefix + "Total laps",
                before.totalLaps(),
                after.totalLaps()
        );

        changes += printChange(
                prefix + "Last lap millis",
                before.lastLapMillis(),
                after.lastLapMillis()
        );

        changes += printChange(
                prefix + "Best lap millis",
                before.bestLapMillis(),
                after.bestLapMillis()
        );

        changes += printChange(
                prefix + "Gap",
                before.gap(),
                after.gap()
        );

        changes += printChange(
                prefix + "Interval",
                before.interval(),
                after.interval()
        );

        changes += printChange(
                prefix + "In pit",
                before.inPit(),
                after.inPit()
        );

        changes += printChange(
                prefix + "Last lap timestamp",
                before.lastLapTimestamp(),
                after.lastLapTimestamp()
        );

        return changes;
    }

    // ==================================================
    // PARTICIPANT INDEX
    // ==================================================

    private Map<String, LiveTimingEntry>
    indexParticipants(LiveRaceSnapshot snapshot) {

        Map<String, LiveTimingEntry> result =
                new HashMap<>();

        for (LiveTimingEntry entry :
                snapshot.entries()) {

            result.put(
                    entry.participantId(),
                    entry
            );
        }

        return result;
    }

    // ==================================================
    // FIELD CHANGE
    // ==================================================

    private int printChange(
            String field,
            Object before,
            Object after) {

        if (Objects.equals(before, after)) {

            return 0;
        }

        System.out.println(
                field
                        + ": "
                        + before
                        + " -> "
                        + after
        );

        return 1;
    }

    // ==================================================
    // FINAL SUMMARY
    // ==================================================

    private synchronized void printSummary() {

        System.out.println();

        System.out.println(
                "======================================"
        );

        System.out.println(
                "DIAGNOSTIC SUMMARY"
        );

        System.out.println(
                "======================================"
        );

        System.out.println(
                "Total parsed updates: "
                        + totalUpdates
        );

        System.out.println(
                "Newer timestamp updates: "
                        + newerUpdates
        );

        System.out.println(
                "Duplicate updates: "
                        + duplicateUpdates
        );

        System.out.println(
                "Same timestamp conflicts: "
                        + conflictingUpdates
        );

        System.out.println(
                "Older timestamp updates: "
                        + olderUpdates
        );

        System.out.println(
                "Missing timestamp updates: "
                        + missingTimestampUpdates
        );

        System.out.println(
                "Invalid updates: "
                        + invalidUpdates
        );

        System.out.println(
                "======================================"
        );
    }

    // ==================================================
    // URL VALIDATION
    // ==================================================

    private static String extractSlug(String url) {

        URI uri = URI.create(url);

        if (!"https".equalsIgnoreCase(
                uri.getScheme()
        )

                || !"live.racefacer.com".equalsIgnoreCase(
                uri.getHost()
        )

                || uri.getUserInfo() != null

                || (uri.getPort() != -1
                && uri.getPort() != 443)) {

            throw new IllegalArgumentException(
                    "Invalid RaceFacer URL"
            );
        }

        String path = uri.getPath();

        if (path == null) {

            throw new IllegalArgumentException(
                    "Missing track slug"
            );
        }

        String slug = path.replaceAll(
                "^/+|/+$",
                ""
        );

        if (!slug.matches(
                "[a-zA-Z0-9_-]{1,512}"
        )) {

            throw new IllegalArgumentException(
                    "Invalid track slug"
            );
        }

        return slug;
    }

    // ==================================================
    // DIAGNOSTIC SNAPSHOT
    // ==================================================

    private record DiagnosticSnapshot(
            LiveRaceSnapshot snapshot,
            Instant dataTimestamp,
            Instant socketTimestamp,
            Instant receivedAt,
            String fingerprint
    ) {
    }
}