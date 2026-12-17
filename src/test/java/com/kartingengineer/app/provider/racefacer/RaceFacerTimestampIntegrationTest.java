package com.kartingengineer.app.provider.racefacer;

import com.kartingengineer.app.dto.LivePitStopRequest;
import com.kartingengineer.app.dto.LiveRaceConfigurationDto;

import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.common.*;

import com.kartingengineer.app.service.LiveConnectionService;
import com.kartingengineer.app.service.LivePitService;
import com.kartingengineer.app.service.LiveRaceConfigurationService;

import io.socket.client.Socket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RaceFacerTimestampIntegrationTest {

    private static final String SLUG =
            "sofiakarting";

    private static final long GENERATION = 1L;

    private RaceFacerAdapter adapter;

    private RaceFacerDataParser parser;

    private LiveTimingListener listener;

    private Socket socket;

    @BeforeEach
    void setUp() {

        parser = new RaceFacerDataParser(
                JsonMapper.builder().build()
        );

        adapter = new RaceFacerAdapter(parser);

        listener = mock(LiveTimingListener.class);

        socket = mock(Socket.class);

        ReflectionTestUtils.setField(
                adapter,
                "listener",
                listener
        );

        ReflectionTestUtils.setField(
                adapter,
                "socket",
                socket
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionGeneration",
                GENERATION
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTED
        );
    }

    // ==================================================
    // FRESH SNAPSHOTS
    // ==================================================

    @Test
    void shouldPublishFreshSnapshot() {

        long timestamp =
                Instant.now().getEpochSecond() - 2;

        receive(
                createPayload(
                        timestamp,
                        timestamp + 1,
                        20,
                        53000L
                )
        );

        LiveRaceSnapshot snapshot =
                latestSnapshot();

        assertEquals(
                TimingProviderType.RACEFACER,
                snapshot.providerType()
        );

        assertEquals(
                20,
                snapshot.entries().getFirst()
                        .totalLaps()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(snapshot);
    }

    @Test
    void shouldPreserveActualDataAge() {

        long timestamp =
                Instant.now().getEpochSecond() - 40;

        receive(
                createPayload(
                        timestamp,
                        Instant.now().getEpochSecond(),
                        20,
                        53000L
                )
        );

        LiveRaceSnapshot snapshot =
                latestSnapshot();

        assertEquals(
                Instant.ofEpochSecond(timestamp),
                snapshot.receivedAt()
        );

        assertTrue(
                snapshot.receivedAt().isBefore(
                        Instant.now().minusSeconds(10)
                )
        );
    }

    // ==================================================
    // STALE SNAPSHOTS
    // ==================================================

    @Test
    void shouldRejectStaleDataDespiteFreshSocketTimestamp() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        now - 1014,
                        now,
                        20,
                        53000L
                )
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    @Test
    void shouldRecoverAfterStaleSnapshot() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        now - 100,
                        now,
                        20,
                        53000L
                )
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        receive(
                createPayload(
                        now - 1,
                        now,
                        21,
                        54000L
                )
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertEquals(
                21,
                latestSnapshot().entries()
                        .getFirst().totalLaps()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    // ==================================================
    // DUPLICATE SNAPSHOTS
    // ==================================================

    @Test
    void shouldIgnoreDuplicateWithoutRefreshingDataAge() {

        long now =
                Instant.now().getEpochSecond();

        String firstPayload =
                createPayload(
                        now - 3,
                        now - 1,
                        20,
                        53000L
                );

        receive(firstPayload);

        LiveRaceSnapshot first =
                latestSnapshot();

        String duplicate =
                createPayload(
                        now - 3,
                        now,
                        20,
                        53000L
                );

        receive(duplicate);

        LiveRaceSnapshot current =
                latestSnapshot();

        assertSame(first, current);

        assertEquals(
                first.receivedAt(),
                current.receivedAt()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    @Test
    void shouldRejectConflictingDataAtSameTimestamp() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        now - 2,
                        now,
                        20,
                        53000L
                )
        );

        LiveRaceSnapshot first =
                latestSnapshot();

        receive(
                createPayload(
                        now - 2,
                        now,
                        21,
                        54000L
                )
        );

        assertSame(
                first,
                latestSnapshot()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    // ==================================================
    // OUT OF ORDER SNAPSHOTS
    // ==================================================

    @Test
    void shouldRejectOlderSnapshotAndPreserveFreshData() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        now - 2,
                        now,
                        21,
                        54000L
                )
        );

        LiveRaceSnapshot first =
                latestSnapshot();

        receive(
                createPayload(
                        now - 5,
                        now,
                        20,
                        53000L
                )
        );

        assertSame(
                first,
                latestSnapshot()
        );

        assertEquals(
                21,
                latestSnapshot().entries()
                        .getFirst().totalLaps()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        verify(listener, times(1))
                .onSnapshot(any());
    }

    // ==================================================
    // INVALID TIMESTAMPS
    // ==================================================

    @Test
    void shouldRejectMissingDataTimestamp() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        null,
                        now,
                        20,
                        53000L
                )
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    @Test
    void shouldRejectExcessiveFutureTimestamp() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        now + 30,
                        now,
                        20,
                        53000L
                )
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    @Test
    void shouldRejectMalformedJson() {

        receive("{ invalid json");

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    // ==================================================
    // EVENT FILTERING
    // ==================================================

    @Test
    void shouldIgnoreEventsFromDifferentTrack() {

        long now =
                Instant.now().getEpochSecond();

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processIncomingEvent",
                SLUG,
                GENERATION,
                socket,
                new Object[]{
                        "another-track",
                        createPayload(
                                now - 1,
                                now,
                                20,
                                53000L
                        )
                }
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    // ==================================================
    // CONNECTION HEALTH MONITOR
    // ==================================================

    @Test
    void shouldRemainConnectedDuringRaceEventSilence() {

        Instant oldTimestamp =
                Instant.now().minusSeconds(120);

        String payload =
                createPayload(
                        oldTimestamp.getEpochSecond(),
                        oldTimestamp.getEpochSecond(),
                        20,
                        53000L
                );

        LiveRaceSnapshot oldSnapshot =
                parser.parse(
                        payload,
                        oldTimestamp
                ).orElseThrow();

        RaceFacerTimestampValidator validator =
                (RaceFacerTimestampValidator)
                        ReflectionTestUtils.getField(
                                adapter,
                                "timestampValidator"
                        );

        assertNotNull(validator);

        assertEquals(
                RaceFacerTimestampValidator
                        .ValidationResult.ACCEPTED,

                validator.accept(
                        oldTimestamp,
                        oldTimestamp,
                        parser.createFingerprint(
                                oldSnapshot
                        )
                )
        );

        ReflectionTestUtils.setField(
                adapter,
                "latestSnapshot",
                oldSnapshot
        );

        RaceFacerConnectionMonitor monitor =
                (RaceFacerConnectionMonitor)
                        ReflectionTestUtils.getField(
                                adapter,
                                "connectionMonitor"
                        );

        assertNotNull(monitor);

        monitor.startConnection(
                oldTimestamp.minusSeconds(2)
        );

        monitor.recordConnected(
                oldTimestamp.minusSeconds(1)
        );

        monitor.recordValidData(oldTimestamp);

        ReflectionTestUtils.setField(
                adapter,
                "connectionRequested",
                true
        );

        assertTrue(monitor.isConnected());

        adapter.monitorDataFreshness();

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertSame(
                oldSnapshot,
                latestSnapshot()
        );

        assertTrue(monitor.isConnected());

        assertEquals(
                oldTimestamp,
                monitor.getLastValidDataAt()
        );

        assertTrue(
                adapter.getNextReconnectAt().isEmpty()
        );

        assertEquals(
                0,
                adapter.getReconnectAttempt()
        );

        verifyNoInteractions(listener);
    }

    // ==================================================
    // INITIAL HTTP SNAPSHOT VALIDATION
    // ==================================================

    @Test
    void shouldRejectStaleInitialHttpSnapshot() {

        Instant now = Instant.now();

        String payload =
                createPayload(
                        now.getEpochSecond() - 1014,
                        now.getEpochSecond(),
                        20,
                        53000L
                );

        Optional<?> prepared =
                ReflectionTestUtils.invokeMethod(
                        adapter,
                        "prepareSnapshot",
                        payload,
                        now
                );

        assertNotNull(prepared);

        assertTrue(prepared.isPresent());

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTING
        );

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processPreparedSnapshot",
                GENERATION,
                socket,
                prepared.orElseThrow()
        );

        assertEquals(
                ConnectionStatus.STALE,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    // ==================================================
    // PIT STOP INTEGRATION
    // ==================================================

    @Test
    void shouldNotCompletePitUsingDataOlderThanPitEntry() {

        long now =
                Instant.now().getEpochSecond();

        receive(
                createPayload(
                        now - 4,
                        now,
                        20,
                        53000L
                )
        );

        LiveConnectionService connectionService =
                mock(LiveConnectionService.class);

        LiveRaceConfigurationService configurationService =
                mock(LiveRaceConfigurationService.class);

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        1,
                        15,
                        30,
                        120,
                        5,
                        List.of(
                                List.of(21, 22, 23)
                        )
                );

        when(configurationService.getConfiguration())
                .thenReturn(
                        new LiveRaceConfigurationDto(
                                true,
                                GENERATION,
                                TimingProviderType.RACEFACER,
                                latestSnapshot().sessionId(),
                                "Sr5",
                                configuration
                        )
                );

        LivePitService pitService =
                new LivePitService(
                        configurationService,
                        connectionService
                );

        publishConnectionState(
                connectionService,
                latestSnapshot()
        );

        LivePitStop declared =
                pitService.performPitStop(
                        new LivePitStopRequest(
                                GENERATION,
                                latestSnapshot().sessionId(),
                                "Sr5",
                                "29",
                                1,
                                13,
                                20
                        )
                );

        assertNotNull(declared);

        /*
         * A newer provider snapshot arrives after
         * the PIT declaration.
         *
         * However, its source timestamp is older
         * than the actual PIT entry.
         */

        receive(
                createPayload(
                        now - 2,
                        Instant.now().getEpochSecond(),
                        21,
                        125000L
                )
        );

        LiveRaceSnapshot delayedSnapshot =
                latestSnapshot();

        assertEquals(
                21,
                delayedSnapshot.entries()
                        .getFirst().totalLaps()
        );

        assertTrue(
                delayedSnapshot.receivedAt().isBefore(
                        declared.entryTimestamp()
                )
        );

        publishConnectionState(
                connectionService,
                delayedSnapshot
        );

        pitService.updatePitStops();

        assertNotNull(
                pitService.getActivePitStop("29")
        );

        assertNull(
                pitService.getLastCompletedPitStop("29")
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private void receive(String payload) {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processIncomingEvent",
                SLUG,
                GENERATION,
                socket,
                new Object[]{
                        SLUG,
                        payload
                }
        );
    }

    private LiveRaceSnapshot latestSnapshot() {

        return adapter.getLatestSnapshot()
                .orElseThrow();
    }

    private String createPayload(
            Long dataTimestamp,
            long socketTimestamp,
            int totalLaps,
            Long lapTime) {

        return """
                {
                  "data": {
                    "timestamp": %s,
                    "timestamp_socket": %d,
                    "event_name": "Sr5",
                    "status_string": "in_progress",
                    "is_finished_results": false,
                    "is_endurance": false,
                    "time_left_in_seconds": 600,
                    "runs": [
                      {
                        "id": 29,
                        "name": "Driver One",
                        "team": "Team Alpha",
                        "pos": 1,
                        "kart_number": "13",
                        "total_laps": %d,
                        "last_time_raw": %s,
                        "best_time_raw": 52000,
                        "in_pit": false
                      }
                    ]
                  }
                }
                """.formatted(
                dataTimestamp == null
                        ? "null"
                        : dataTimestamp.toString(),

                socketTimestamp,

                totalLaps,

                lapTime == null
                        ? "null"
                        : lapTime.toString()
        );
    }

    private void publishConnectionState(
            LiveConnectionService connectionService,
            LiveRaceSnapshot snapshot) {

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(
                        OperatingMode.LIVE,
                        TimingProviderType.RACEFACER,
                        adapter.getConnectionStatus(),
                        snapshot.receivedAt(),
                        snapshot.receivedAt(),
                        "Test connection"
                );

        when(connectionService.getConnectionState())
                .thenReturn(
                        new LiveConnectionService
                                .LiveConnectionState(
                                GENERATION,
                                info,
                                snapshot
                        )
                );
    }
}