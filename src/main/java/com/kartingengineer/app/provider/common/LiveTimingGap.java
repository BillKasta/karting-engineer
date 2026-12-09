package com.kartingengineer.app.provider.common;

public record LiveTimingGap(

        Long milliseconds,

        Integer laps,

        String displayText

) {

    public LiveTimingGap {

        if (milliseconds != null
                && milliseconds < 0) {

            throw new IllegalArgumentException(
                    "Gap milliseconds cannot be negative"
            );
        }

        if (laps != null && laps < 0) {

            throw new IllegalArgumentException(
                    "Gap laps cannot be negative"
            );
        }
    }

    public static LiveTimingGap unknown() {

        return new LiveTimingGap(
                null,
                null,
                null
        );
    }

    public static LiveTimingGap fromMilliseconds(
            long milliseconds) {

        return new LiveTimingGap(
                milliseconds,
                null,
                null
        );
    }

    public static LiveTimingGap fromLaps(int laps) {

        return new LiveTimingGap(
                null,
                laps,
                null
        );
    }

    public static LiveTimingGap fromDisplayText(
            String displayText) {

        return new LiveTimingGap(
                null,
                null,
                displayText
        );
    }
}