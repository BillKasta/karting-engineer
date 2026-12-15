package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;
import com.kartingengineer.app.dto.LiveRaceConfigurationDto;
import com.kartingengineer.app.dto.LiveRaceConfigurationRequest;

import com.kartingengineer.app.model.LiveRaceConfiguration;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LiveRaceConfigurationServiceTest {

    private LiveParticipantService participantService;

    private LiveRaceConfigurationService service;

    @BeforeEach
    void setUp() {

        participantService =
                mock(LiveParticipantService.class);

        service =
                new LiveRaceConfigurationService(
                        participantService
                );

        configureSnapshot(

                1L,

                "race-1",

                createParticipant("29", 13),

                createParticipant("30", 17)
        );
    }

    private LiveParticipantDto createParticipant(
            String participantId,
            Integer kartNumber) {

        return new LiveParticipantDto(

                TimingProviderType.PIXELCOM,

                participantId,

                "Team " + participantId,

                null,

                1,

                kartNumber,

                20,

                53000L,

                52000L,

                null
        );
    }

    private void configureSnapshot(

            long generation,

            String sessionId,

            LiveParticipantDto... participants) {

        when(
                participantService.getParticipantSnapshot()
        ).thenReturn(

                new LiveParticipantSnapshot(

                        generation,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.CONNECTED,

                        sessionId,

                        "Endurance Race",

                        Instant.now(),

                        true,

                        List.of(participants)
                )
        );
    }

    private LiveRaceConfiguration validConfiguration() {

        return new LiveRaceConfiguration(

                2,

                15,

                30,

                120,

                5,

                List.of(

                        List.of(21, 22, 23),

                        List.of(24, 25, 26)
                )
        );
    }

    private LiveRaceConfigurationRequest createRequest(
            LiveRaceConfiguration configuration) {

        return new LiveRaceConfigurationRequest(

                1L,

                "race-1",

                "Endurance Race",

                configuration
        );
    }

    private void assertBadRequest(
            LiveRaceConfiguration configuration) {

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.configure(
                                createRequest(configuration)
                        )
                );

        assertEquals(

                HttpStatus.BAD_REQUEST,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldStartWithoutConfiguration() {

        assertFalse(
                service.isConfigured()
        );
    }

    @Test
    void shouldAcceptValidConfiguration() {

        LiveRaceConfigurationDto result =
                service.configure(

                        createRequest(
                                validConfiguration()
                        )
                );

        assertTrue(
                result.configured()
        );

        assertEquals(

                2,

                result.configuration().pitLaneCount()
        );

        assertEquals(

                120,

                result.configuration().minPitSeconds()
        );

        assertEquals(

                5,

                result.configuration().minimumPitStops()
        );
    }

    @Test
    void shouldAcceptOptionalStintAndPitStopLimits() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(

                        1,

                        null,

                        null,

                        120,

                        null,

                        List.of(
                                List.of(21, 22)
                        )
                );

        LiveRaceConfigurationDto result =
                service.configure(
                        createRequest(configuration)
                );

        assertTrue(result.configured());

        assertNull(
                result.configuration().minStintMinutes()
        );

        assertNull(
                result.configuration().maxStintMinutes()
        );

        assertNull(
                result.configuration().minimumPitStops()
        );
    }

    @Test
    void shouldRejectInvalidPitLaneCount() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        11,

                        15,

                        30,

                        120,

                        5,

                        List.of(
                                List.of(21)
                        )
                )
        );
    }

    @Test
    void shouldRejectInvalidPitTime() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        1,

                        15,

                        30,

                        0,

                        5,

                        List.of(
                                List.of(21)
                        )
                )
        );
    }

    @Test
    void shouldRejectInvalidStintRange() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        1,

                        40,

                        30,

                        120,

                        5,

                        List.of(
                                List.of(21)
                        )
                )
        );
    }

    @Test
    void shouldRejectNegativeMinimumPitStops() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        1,

                        15,

                        30,

                        120,

                        -1,

                        List.of(
                                List.of(21)
                        )
                )
        );
    }

    @Test
    void shouldRejectMismatchedLaneCount() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        2,

                        15,

                        30,

                        120,

                        5,

                        List.of(
                                List.of(21)
                        )
                )
        );
    }

    @Test
    void shouldRejectEmptyPitLane() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        1,

                        15,

                        30,

                        120,

                        5,

                        List.of(
                                List.of()
                        )
                )
        );
    }

    @Test
    void shouldRejectDuplicatePitKarts() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        2,

                        15,

                        30,

                        120,

                        5,

                        List.of(

                                List.of(21, 22),

                                List.of(23, 21)
                        )
                )
        );
    }

    @Test
    void shouldRejectKartAlreadyAssignedToParticipant() {

        assertBadRequest(

                new LiveRaceConfiguration(

                        1,

                        15,

                        30,

                        120,

                        5,

                        List.of(
                                List.of(13, 21)
                        )
                )
        );
    }

    @Test
    void shouldRejectUnknownActiveKartNumber() {

        configureSnapshot(

                1L,

                "race-1",

                createParticipant("29", null)
        );

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.configure(

                                createRequest(
                                        validConfiguration()
                                )
                        )
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectConfigurationWithoutParticipants() {

        configureSnapshot(
                1L,
                "race-1"
        );

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.configure(

                                createRequest(
                                        validConfiguration()
                                )
                        )
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectOldConnectionGeneration() {

        LiveRaceConfigurationRequest request =
                new LiveRaceConfigurationRequest(

                        0L,

                        "race-1",

                        "Endurance Race",

                        validConfiguration()
                );

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.configure(request)
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldClearConfigurationAfterConnectionChange() {

        service.configure(

                createRequest(
                        validConfiguration()
                )
        );

        configureSnapshot(

                2L,

                "race-1",

                createParticipant("29", 13)
        );

        assertFalse(
                service.isConfigured()
        );
    }

    @Test
    void shouldClearConfigurationAfterSessionChange() {

        service.configure(

                createRequest(
                        validConfiguration()
                )
        );

        configureSnapshot(

                1L,

                "race-2",

                createParticipant("29", 13)
        );

        assertFalse(
                service.isConfigured()
        );
    }

    @Test
    void shouldPreserveConfigurationDuringTemporaryDataLoss() {

        service.configure(

                createRequest(
                        validConfiguration()
                )
        );

        when(
                participantService.getParticipantSnapshot()
        ).thenReturn(

                new LiveParticipantSnapshot(

                        1L,

                        TimingProviderType.PIXELCOM,

                        ConnectionStatus.STALE,

                        null,

                        null,

                        null,

                        false,

                        List.of()
                )
        );

        assertTrue(
                service.isConfigured()
        );
    }

    @Test
    void shouldRejectReplacingExistingConfiguration() {

        service.configure(

                createRequest(
                        validConfiguration()
                )
        );

        ResponseStatusException exception =
                assertThrows(

                        ResponseStatusException.class,

                        () -> service.configure(

                                createRequest(
                                        validConfiguration()
                                )
                        )
                );

        assertEquals(

                HttpStatus.CONFLICT,

                exception.getStatusCode()
        );
    }

    @Test
    void shouldClearConfigurationManually() {

        service.configure(

                createRequest(
                        validConfiguration()
                )
        );

        LiveRaceConfigurationDto result =
                service.clearConfiguration();

        assertFalse(
                result.configured()
        );

        assertNull(
                result.configuration()
        );
    }

    @Test
    void shouldPreserveInitialPitKartOrder() {

        service.configure(

                createRequest(
                        validConfiguration()
                )
        );

        List<List<Integer>> lanes =
                service.getConfiguration()
                        .configuration()
                        .initialPitKarts();

        assertEquals(

                List.of(21, 22, 23),

                lanes.get(0)
        );

        assertEquals(

                List.of(24, 25, 26),

                lanes.get(1)
        );
    }
}