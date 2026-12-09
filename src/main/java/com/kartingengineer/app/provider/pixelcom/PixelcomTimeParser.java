package com.kartingengineer.app.provider.pixelcom;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PixelcomTimeParser {

    private static final Pattern TIME_PATTERN =
            Pattern.compile(
                    "^\\+?(?:(\\d{1,6}):)?(\\d{1,6})[.,](\\d{1,3})$"
            );

    private PixelcomTimeParser() {
    }

    public static Long parseMillis(String value) {

        if (value == null || value.isBlank()) {

            return null;
        }

        Matcher matcher =
                TIME_PATTERN.matcher(value.trim());

        if (!matcher.matches()) {

            return null;
        }

        long minutes = matcher.group(1) == null

                ? 0L

                : Long.parseLong(matcher.group(1));

        long seconds =
                Long.parseLong(matcher.group(2));

        if (matcher.group(1) != null && seconds >= 60) {

            return null;
        }

        String fraction = matcher.group(3);

        String normalizedFraction =
                (fraction + "000").substring(0, 3);

        long milliseconds =
                Long.parseLong(normalizedFraction);

        return minutes * 60_000L
                + seconds * 1000L
                + milliseconds;
    }

    public static Long parseLapMillis(String value) {

        Long milliseconds = parseMillis(value);

        if (milliseconds == null || milliseconds <= 0) {

            return null;
        }

        return milliseconds;
    }
}