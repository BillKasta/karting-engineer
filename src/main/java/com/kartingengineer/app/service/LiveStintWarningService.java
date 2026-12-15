package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LivePitWarningDto;
import com.kartingengineer.app.dto.LiveStintStatusDto;
import com.kartingengineer.app.dto.LiveStintWarningDto;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class LiveStintWarningService {

    private final LiveStintMonitoringService stintService;

    public LiveStintWarningService(
            LiveStintMonitoringService stintService) {

        this.stintService = stintService;
    }

    public List<LiveStintWarningDto> getMyTeamWarnings() {

        LiveStintStatusDto stint =
                stintService.getMyTeamStint();

        if (!canEvaluate(stint)
                || stint.maximumMillis() == null
                || stint.stintKey() == null) {

            return List.of();
        }

        List<LiveStintWarningDto> warnings =
                new ArrayList<>();

        long maximum = stint.maximumMillis();

        long elapsed = stint.elapsedMillis();

        long twoMinuteThreshold =
                maximum - 120000L;

        long oneMinuteThreshold =
                maximum - 60000L;

        if (twoMinuteThreshold >= 0
                && elapsed >= twoMinuteThreshold) {

            warnings.add(
                    createWarning(

                            stint,

                            LiveStintWarningDto.WarningType
                                    .TWO_MINUTES_REMAINING,

                            "Maximum stint in two minutes or less"
                    )
            );
        }

        if (oneMinuteThreshold >= 0
                && elapsed >= oneMinuteThreshold) {

            warnings.add(
                    createWarning(

                            stint,

                            LiveStintWarningDto.WarningType
                                    .ONE_MINUTE_REMAINING,

                            "Maximum stint in one minute or less"
                    )
            );
        }

        if (elapsed >= maximum) {

            warnings.add(
                    createWarning(

                            stint,

                            LiveStintWarningDto.WarningType
                                    .MAXIMUM_REACHED,

                            "Maximum stint time reached"
                    )
            );
        }

        return List.copyOf(warnings);
    }

    public LivePitWarningDto getPitWarning(
            String participantId) {

        LiveStintStatusDto stint =
                stintService.getMyTeamStint();

        if (!stint.visible()

                || !Objects.equals(
                participantId,
                stint.participantId()
        )) {

            return noWarning(

                    participantId,

                    "No warning required for other teams"
            );
        }

        if (stint.minimumMillis() == null) {

            return noWarning(

                    participantId,

                    "No minimum stint configured"
            );
        }

        if (!canEvaluate(stint)) {

            return new LivePitWarningDto(

                    true,

                    participantId,

                    stint.teamName(),

                    stint.kartNumber(),

                    stint.elapsedMillis(),

                    stint.minimumMillis(),

                    null,

                    true,

                    "Minimum stint compliance cannot be verified"
            );
        }

        long remaining = Math.max(

                0L,

                stint.minimumMillis()
                        - stint.elapsedMillis()
        );

        boolean warningRequired = remaining > 0;

        return new LivePitWarningDto(

                warningRequired,

                participantId,

                stint.teamName(),

                stint.kartNumber(),

                stint.elapsedMillis(),

                stint.minimumMillis(),

                remaining,

                stint.estimated(),

                warningRequired

                        ? "Estimated minimum stint has not been reached"

                        : "Estimated minimum stint has been reached"
        );
    }

    private boolean canEvaluate(
            LiveStintStatusDto stint) {

        if (!stint.visible()

                || !stint.dataAvailable()

                || stint.elapsedMillis() == null) {

            return false;
        }

        return switch (stint.status()) {

            case BELOW_MINIMUM,

                 WITHIN_LIMITS,

                 TWO_MINUTES_REMAINING,

                 ONE_MINUTE_REMAINING,

                 MAXIMUM_REACHED,

                 MAXIMUM_EXCEEDED -> true;

            default -> false;
        };
    }

    private LiveStintWarningDto createWarning(

            LiveStintStatusDto stint,

            LiveStintWarningDto.WarningType type,

            String message) {

        long maximum = stint.maximumMillis();

        long elapsed = stint.elapsedMillis();

        String warningId = stint.stintKey()

                + ":" + type.name();

        return new LiveStintWarningDto(

                warningId,

                stint.participantId(),

                stint.teamName(),

                stint.kartNumber(),

                stint.stintNumber(),

                type,

                elapsed,

                maximum,

                Math.max(
                        0L,
                        maximum - elapsed
                ),

                stint.estimated(),

                stint.estimated()

                        ? "Estimated: " + message

                        : message
        );
    }

    private LivePitWarningDto noWarning(

            String participantId,

            String message) {

        return new LivePitWarningDto(

                false,

                participantId,

                null,

                null,

                null,

                null,

                null,

                false,

                message
        );
    }
}