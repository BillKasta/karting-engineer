package com.kartingengineer.app.provider;

import com.kartingengineer.app.provider.common.DetectedTimingProvider;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TimingProviderDetectorTest {

    private final TimingProviderDetector detector =
            new TimingProviderDetector();

    @Test
    void shouldDetectPixelcom() {

        DetectedTimingProvider result = detector.detect(
                "https://livetiming.pixelcom.io/livetiming/"
                        + "?token=sub-c-test-token"
        );

        assertEquals(
                TimingProviderType.PIXELCOM,
                result.providerType()
        );

        assertEquals(
                "sub-c-test-token",
                result.connectionIdentifier()
        );
    }

    @Test
    void shouldDetectRaceFacer() {

        DetectedTimingProvider result = detector.detect(
                "https://live.racefacer.com/kartplanet"
        );

        assertEquals(
                TimingProviderType.RACEFACER,
                result.providerType()
        );

        assertEquals(
                "kartplanet",
                result.connectionIdentifier()
        );
    }

    @Test
    void shouldDetectKartTimer() {

        DetectedTimingProvider result = detector.detect(
                "https://kart-timer.com/drivers/"
                        + "?p=livescreen&track=68"
        );

        assertEquals(
                TimingProviderType.KART_TIMER,
                result.providerType()
        );

        assertEquals(
                "68",
                result.connectionIdentifier()
        );
    }

    @Test
    void shouldRejectUnsupportedProvider() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://example.com/live"
                )
        );
    }

    @Test
    void shouldRejectHttpUrl() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "http://live.racefacer.com/kartplanet"
                )
        );
    }

    @Test
    void shouldRejectMissingPixelcomToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://livetiming.pixelcom.io/livetiming/"
                )
        );
    }

    @Test
    void shouldRejectMissingKartTimerTrack() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://kart-timer.com/drivers/?p=livescreen"
                )
        );
    }

    @Test
    void shouldRejectInvalidKartTimerTrack() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://kart-timer.com/drivers/"
                                + "?p=livescreen&track=abc"
                )
        );
    }

    @Test
    void shouldRejectCredentialsInUrl() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://user@live.racefacer.com/kartplanet"
                )
        );
    }

    @Test
    void shouldRejectUnsupportedPort() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://live.racefacer.com:8080/kartplanet"
                )
        );
    }

    @Test
    void shouldRejectFakeProviderDomain() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://live.racefacer.com.example.org/kartplanet"
                )
        );
    }

    @Test
    void shouldRejectDuplicateParameters() {

        assertThrows(
                IllegalArgumentException.class,
                () -> detector.detect(
                        "https://kart-timer.com/drivers/"
                                + "?p=livescreen&track=68&track=31"
                )
        );
    }

    @Test
    void shouldNotExposeTokenInToString() {

        DetectedTimingProvider result = detector.detect(
                "https://livetiming.pixelcom.io/livetiming/"
                        + "?token=sub-c-test-token"
        );

        assertFalse(
                result.toString().contains("sub-c-test-token")
        );
    }
}