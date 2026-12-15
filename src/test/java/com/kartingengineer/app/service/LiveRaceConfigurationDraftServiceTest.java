package com.kartingengineer.app.service;

import com.kartingengineer.app.model.LiveRaceConfiguration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LiveRaceConfigurationDraftServiceTest {

    private LiveRaceConfigurationDraftService service;

    @BeforeEach
    void setUp() {

        service = new LiveRaceConfigurationDraftService(
                new LiveRaceConfigurationValidator()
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
                        List.of(13, 22, 23),
                        List.of(24, 25, 26)
                )
        );
    }

    @Test
    void shouldInitiallyHaveNoDraft() {

        assertFalse(service.hasDraft());
        assertTrue(service.getDraft().isEmpty());
    }

    @Test
    void shouldSaveWithoutLiveConnection() {

        LiveRaceConfiguration configuration =
                validConfiguration();

        service.saveDraft(configuration);

        assertTrue(service.hasDraft());

        assertEquals(
                configuration,
                service.getDraft().orElseThrow()
        );
    }

    @Test
    void shouldReplaceExistingDraft() {

        service.saveDraft(validConfiguration());

        LiveRaceConfiguration replacement =
                new LiveRaceConfiguration(
                        1,
                        null,
                        null,
                        90,
                        null,
                        List.of(List.of(30, 31))
                );

        service.saveDraft(replacement);

        assertEquals(
                replacement,
                service.getDraft().orElseThrow()
        );
    }

    @Test
    void shouldClearDraft() {

        service.saveDraft(validConfiguration());

        service.clearDraft();

        assertFalse(service.hasDraft());
    }

    @Test
    void shouldRejectInvalidLaneCount() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        11, null, null, 120, null,
                        List.of(List.of(13))
                );

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveDraft(configuration)
        );
    }

    @Test
    void shouldRejectInvalidMinimumPitTime() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        1, null, null, 0, null,
                        List.of(List.of(13))
                );

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveDraft(configuration)
        );
    }

    @Test
    void shouldRejectInvalidStintRange() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        1, 30, 15, 120, null,
                        List.of(List.of(13))
                );

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveDraft(configuration)
        );
    }

    @Test
    void shouldRejectDuplicateKartNumbers() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        2, null, null, 120, null,
                        List.of(
                                List.of(13, 22),
                                List.of(13, 23)
                        )
                );

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveDraft(configuration)
        );
    }

    @Test
    void shouldRejectEmptyPitLane() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        1, null, null, 120, null,
                        List.of(List.of())
                );

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveDraft(configuration)
        );
    }

    @Test
    void shouldPreserveDraftAfterInvalidUpdate() {

        LiveRaceConfiguration original =
                validConfiguration();

        service.saveDraft(original);

        LiveRaceConfiguration invalid =
                new LiveRaceConfiguration(
                        1, null, null, -1, null,
                        List.of(List.of(13))
                );

        assertThrows(
                ResponseStatusException.class,
                () -> service.saveDraft(invalid)
        );

        assertEquals(
                original,
                service.getDraft().orElseThrow()
        );
    }

    @Test
    void shouldAcceptOptionalRules() {

        LiveRaceConfiguration configuration =
                new LiveRaceConfiguration(
                        1, null, null, 120, null,
                        List.of(List.of(13, 22))
                );

        service.saveDraft(configuration);

        assertTrue(service.hasDraft());
    }
}