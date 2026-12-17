package com.kartingengineer.app.provider.karttimer;

import com.kartingengineer.app.provider.LiveTimingListener;
import com.kartingengineer.app.provider.common.*;
import com.kartingengineer.app.service.LiveDataAvailabilityPolicy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KartTimerConnectionHealthIntegrationTest {

    private static final long GENERATION = 1L;

    private KartTimerAdapter adapter;

    private KartTimerDataParser parser;

    private LiveTimingListener listener;

    @BeforeEach
    void setUp() {

        parser = new KartTimerDataParser(
                JsonMapper.builder().build()
        );

        adapter = new KartTimerAdapter(parser);

        listener = mock(LiveTimingListener.class);

        ReflectionTestUtils.setField(
                adapter,
                "connectionGeneration",
                GENERATION
        );

        ReflectionTestUtils.setField(
                adapter,
                "listener",
                listener
        );

        ReflectionTestUtils.setField(
                adapter,
                "connectionStatus",
                ConnectionStatus.CONNECTING
        );
    }

    @AfterEach
    void tearDown() {

        adapter.disconnect();
    }

    // ==================================================
    // SUCCESSFUL POLLING
    // ==================================================

    @Test
    void shouldConnectAfterSuccessfulPoll() {

        KartTimerDataParser.RaceInformation information =
                createRaceInformation(9);

        receive(information);

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertSame(
                information,
                adapter.getLatestRaceInformation()
                        .orElseThrow()
        );

        verify(listener)
                .onConnectionStatusChanged(
                        eq(ConnectionStatus.CONNECTED),
                        anyString()
                );
    }

    @Test
    void shouldRemainConnectedWithoutParticipants() {

        KartTimerDataParser.RaceInformation information =
                createRaceInformation(0);

        receive(information);

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertFalse(
                adapter.getLatestRaceInformation()
                        .orElseThrow()
                        .hasParticipants()
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );
    }

    @Test
    void shouldRemainConnectedWithUnchangedRaceInformation() {

        KartTimerDataParser.RaceInformation information =
                createRaceInformation(9);

        receive(information);

        receive(information);

        receive(information);

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertEquals(
                3L,
                ReflectionTestUtils.getField(
                        adapter,
                        "successfulRequests"
                )
        );

        verify(listener, times(1))
                .onConnectionStatusChanged(
                        eq(ConnectionStatus.CONNECTED),
                        anyString()
                );
    }

    @Test
    void shouldUpdateRaceInformationWithoutPublishingSnapshot() {

        KartTimerDataParser.RaceInformation first =
                createRaceInformation(5);

        KartTimerDataParser.RaceInformation second =
                createRaceInformation(9);

        receive(first);

        receive(second);

        assertSame(
                second,
                adapter.getLatestRaceInformation()
                        .orElseThrow()
        );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getLatestSnapshot().isEmpty()
        );

        verify(listener, never())
                .onSnapshot(any());
    }

    // ==================================================
    // RACE AVAILABILITY PROTECTION
    // ==================================================

    @Test
    void shouldNotAllowRaceActionsWithoutParticipantSnapshot() {

        receive(
                createRaceInformation(9)
        );

        Instant now = Instant.now();

        ProviderConnectionInfo connectionInfo =
                new ProviderConnectionInfo(
                        OperatingMode.LIVE,
                        TimingProviderType.KART_TIMER,
                        adapter.getConnectionStatus(),
                        now,
                        now,
                        "Kart-Timer polling connected"
                );

        assertEquals(
                ConnectionStatus.CONNECTED,
                adapter.getConnectionStatus()
        );

        assertFalse(
                LiveDataAvailabilityPolicy.isAvailable(
                        connectionInfo,
                        adapter.getLatestSnapshot()
                                .orElse(null),
                        now
                )
        );
    }

    // ==================================================
    // RESPONSE VALIDATION
    // ==================================================

    @Test
    void shouldRejectInvalidResponseStructure() {

        String invalidResponse = """
                {
                    "headinfo": {}
                }
                """;

        assertThrows(
                IllegalArgumentException.class,
                () -> parser.parse(invalidResponse)
        );

        assertTrue(
                adapter.getLatestRaceInformation()
                        .isEmpty()
        );

        assertTrue(
                adapter.getLatestSnapshot()
                        .isEmpty()
        );

        verifyNoInteractions(listener);
    }

    // ==================================================
    // CONNECTION GENERATION PROTECTION
    // ==================================================

    @Test
    void shouldIgnoreInformationFromPreviousConnection() {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processRaceInformation",
                GENERATION - 1,
                createRaceInformation(9)
        );

        assertTrue(
                adapter.getLatestRaceInformation()
                        .isEmpty()
        );

        assertEquals(
                ConnectionStatus.CONNECTING,
                adapter.getConnectionStatus()
        );

        verifyNoInteractions(listener);
    }

    // ==================================================
    // MANUAL DISCONNECTION
    // ==================================================

    @Test
    void shouldIgnorePollingResultsAfterManualDisconnect() {

        receive(
                createRaceInformation(9)
        );

        adapter.disconnect();

        receive(
                createRaceInformation(10)
        );

        assertEquals(
                ConnectionStatus.DISCONNECTED,
                adapter.getConnectionStatus()
        );

        assertTrue(
                adapter.getLatestRaceInformation()
                        .isEmpty()
        );

        assertTrue(
                adapter.getLatestSnapshot()
                        .isEmpty()
        );

        assertEquals(
                0L,
                ReflectionTestUtils.getField(
                        adapter,
                        "successfulRequests"
                )
        );
    }

    // ==================================================
    // HELPERS
    // ==================================================

    private void receive(
            KartTimerDataParser.RaceInformation information) {

        ReflectionTestUtils.invokeMethod(
                adapter,
                "processRaceInformation",
                GENERATION,
                information
        );
    }

    private KartTimerDataParser.RaceInformation
    createRaceInformation(int participantCount) {

        return new KartTimerDataParser.RaceInformation(
                "race-1",
                "1",
                "race",
                "60",
                "30",
                50,
                "running",
                participantCount,
                participantCount == 0
                        ? "No drivers"
                        : null,
                Instant.now()
        );
    }
}