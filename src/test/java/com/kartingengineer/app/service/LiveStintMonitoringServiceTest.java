package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.LivePitStop;
import com.kartingengineer.app.model.LiveRaceConfiguration;
import com.kartingengineer.app.provider.common.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveStintMonitoringServiceTest {

    private LiveMyTeamService myTeamService;

    private LivePitService pitService;

    private LiveRaceConfigurationService configurationService;

    private LiveConnectionService connectionService;

    private LiveStintMonitoringService service;

    @BeforeEach
    void setUp() {

        myTeamService =
                mock(LiveMyTeamService.class);

        pitService =
                mock(LivePitService.class);

        configurationService =
                mock(LiveRaceConfigurationService.class);

        connectionService =
                mock(LiveConnectionService.class);

        service = new LiveStintMonitoringService(

                myTeamService,

                pitService,

                configurationService,

                connectionService
        );

        when(myTeamService.getMyTeam())

                .thenReturn(

                        new LiveMyTeamDto(

                                true,
                                true,
                                1L,
                                TimingProviderType.PIXELCOM,
                                "race-1",
                                "29",
                                "Team Alpha",
                                null,
                                21,
                                1,
                                20
                        )
                );

        when(configurationService.getConfiguration())

                .thenReturn(

                        new LiveRaceConfigurationDto(

                                true,
                                1L,
                                TimingProviderType.PIXELCOM,
                                "race-1",
                                "Endurance Race",

                                new LiveRaceConfiguration(

                                        1,
                                        15,
                                        30,
                                        120,
                                        5,

                                        List.of(
                                                List.of(13, 22)
                                        )
                                )
                        )
                );

        when(pitService.getPitStopHistory())

                .thenReturn(List.of());

        configureConnection(
                Instant.now(),
                ConnectionStatus.CONNECTED
        );
    }

    private void configureConnection(

            Instant timestamp,

            ConnectionStatus status) {

        LiveTimingEntry entry =
                new LiveTimingEntry(

                        "29",
                        "Team Alpha",
                        null,
                        1,
                        21,
                        20,
                        53000L,
                        52000L,
                        LiveTimingGap.unknown(),
                        LiveTimingGap.unknown(),
                        null,
                        null
                );

        LiveRaceSnapshot snapshot =
                new LiveRaceSnapshot(

                        TimingProviderType.PIXELCOM,
                        "race-1",
                        "Endurance Race",
                        LiveSessionType.ENDURANCE,
                        LiveSessionStatus.RUNNING,
                        7200000L,
                        1200000L,
                        6000000L,
                        null,
                        timestamp,
                        List.of(entry)
                );

        ProviderConnectionInfo info =
                new ProviderConnectionInfo(

                        OperatingMode.LIVE,
                        TimingProviderType.PIXELCOM,
                        status,
                        timestamp,
                        timestamp,
                        "Test connection"
                );

        when(connectionService.getConnectionState())

                .thenReturn(

                        new LiveConnectionService
                                .LiveConnectionState(

                                1L,
                                info,
                                snapshot
                        )
                );
    }

    private LiveStintStartRequest createRequest(
            long elapsedSeconds) {

        return new LiveStintStartRequest(

                1L,
                "race-1",
                "Endurance Race",
                "29",
                elapsedSeconds
        );
    }

    @Test
    void shouldReportUnknownStintStart() {

        LiveStintStatusDto result =
                service.getMyTeamStint();

        assertTrue(result.visible());

        assertNull(result.elapsedMillis());

        assertEquals(

                LiveStintStatusDto.Status.UNKNOWN_START,

                result.status()
        );
    }

    @Test
    void shouldAcceptManualStart() {

        LiveStintStatusDto result =
                service.setManualStart(
                        createRequest(600)
                );

        assertTrue(result.estimated());

        assertTrue(
                result.elapsedMillis() >= 600000L
        );

        assertEquals(

                LiveStintStatusDto.Status.BELOW_MINIMUM,

                result.status()
        );
    }

    @Test
    void shouldDetectValidStintRange() {

        LiveStintStatusDto result =
                service.setManualStart(
                        createRequest(1200)
                );

        assertEquals(

                LiveStintStatusDto.Status.WITHIN_LIMITS,

                result.status()
        );

        assertTrue(result.minimumReached());

        assertFalse(result.maximumReached());
    }

    @Test
    void shouldDetectTwoMinuteWarningRange() {

        LiveStintStatusDto result =
                service.setManualStart(
                        createRequest(1690)
                );

        assertEquals(

                LiveStintStatusDto.Status
                        .TWO_MINUTES_REMAINING,

                result.status()
        );
    }

    @Test
    void shouldDetectOneMinuteWarningRange() {

        LiveStintStatusDto result =
                service.setManualStart(
                        createRequest(1750)
                );

        assertEquals(

                LiveStintStatusDto.Status
                        .ONE_MINUTE_REMAINING,

                result.status()
        );
    }

    @Test
    void shouldDetectExceededMaximum() {

        LiveStintStatusDto result =
                service.setManualStart(
                        createRequest(1810)
                );

        assertEquals(

                LiveStintStatusDto.Status
                        .MAXIMUM_EXCEEDED,

                result.status()
        );

        assertTrue(result.maximumReached());
    }

    @Test
    void shouldRejectNegativeManualTime() {

        assertThrows(

                ResponseStatusException.class,

                () -> service.setManualStart(
                        createRequest(-10)
                )
        );
    }

    @Test
    void shouldRejectOldConnectionRequest() {

        LiveStintStartRequest request =
                new LiveStintStartRequest(

                        0L,
                        "race-1",
                        "Endurance Race",
                        "29",
                        600L
                );

        assertThrows(

                ResponseStatusException.class,

                () -> service.setManualStart(request)
        );
    }

    @Test
    void shouldReportUnavailableDuringDataLoss() {

        service.setManualStart(
                createRequest(1200)
        );

        configureConnection(

                Instant.now(),

                ConnectionStatus.STALE
        );

        LiveStintStatusDto result =
                service.getMyTeamStint();

        assertFalse(result.dataAvailable());

        assertNull(result.elapsedMillis());

        assertEquals(

                LiveStintStatusDto.Status
                        .DATA_UNAVAILABLE,

                result.status()
        );
    }

    @Test
    void shouldStartNewStintAfterCompletedPitStop() {

        service.setManualStart(
                createRequest(1200)
        );

        Instant now = Instant.now();

        LivePitStop completed =
                new LivePitStop(

                        1L,
                        1L,
                        "race-1",
                        "29",
                        "Team Alpha",
                        1,
                        13,
                        21,
                        19,
                        now.minusSeconds(150),
                        null,
                        now.minusSeconds(30),
                        125000L
                );

        when(pitService.getPitStopHistory())

                .thenReturn(
                        List.of(completed)
                );

        LiveStintStatusDto result =
                service.getMyTeamStint();

        assertEquals(

                2,

                result.stintNumber()
        );

        assertTrue(

                result.elapsedMillis() >= 30000L
        );

        assertTrue(

                result.elapsedMillis() < 40000L
        );
    }

    @Test
    void shouldStopStintTimerAtPitEntry() {

        service.setManualStart(
                createRequest(600)
        );

        LivePitStop active =
                new LivePitStop(

                        1L,
                        1L,
                        "race-1",
                        "29",
                        "Team Alpha",
                        1,
                        21,
                        13,
                        20,
                        Instant.now(),
                        null,
                        null,
                        null
                );

        when(pitService.getActivePitStop("29"))

                .thenReturn(active);

        LiveStintStatusDto result =
                service.getMyTeamStint();

        assertEquals(

                LiveStintStatusDto.Status.IN_PIT,

                result.status()
        );

        assertTrue(

                result.elapsedMillis() >= 600000L
        );

        assertTrue(

                result.elapsedMillis() < 610000L
        );
    }
}