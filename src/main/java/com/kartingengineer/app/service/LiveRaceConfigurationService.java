package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.LiveParticipantDto;
import com.kartingengineer.app.dto.LiveParticipantSnapshot;
import com.kartingengineer.app.dto.LiveRaceConfigurationDto;
import com.kartingengineer.app.dto.LiveRaceConfigurationRequest;

import com.kartingengineer.app.model.LiveRaceConfiguration;

import com.kartingengineer.app.provider.common.ConnectionStatus;
import com.kartingengineer.app.provider.common.TimingProviderType;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class LiveRaceConfigurationService {

    private final LiveParticipantService
            liveParticipantService;

    private LiveRaceConfiguration configuration;

    private long configuredGeneration = -1;

    private TimingProviderType configuredProvider;

    private String configuredSessionId;

    private String configuredSessionName;

    public LiveRaceConfigurationService(
            LiveParticipantService liveParticipantService) {

        this.liveParticipantService =
                liveParticipantService;
    }

    public synchronized LiveRaceConfigurationDto configure(
            LiveRaceConfigurationRequest request) {

        if (request == null
                || request.connectionGeneration() == null
                || request.configuration() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Connection generation and configuration are required"
            );
        }

        LiveParticipantSnapshot snapshot =
                liveParticipantService
                        .getParticipantSnapshot();

        validateConfigurationContext(snapshot);

        requireLiveData(snapshot);

        if (request.connectionGeneration()
                != snapshot.connectionGeneration()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live timing connection has changed"
            );
        }

        if (!Objects.equals(
                request.sessionId(),
                snapshot.sessionId()
        ) || !Objects.equals(
                request.sessionName(),
                snapshot.sessionName()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live race session has changed"
            );
        }

        if (configuration != null) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live race is already configured"
            );
        }

        LiveRaceConfiguration requestedConfiguration =
                request.configuration();

        validateConfiguration(
                requestedConfiguration,
                snapshot.participants()
        );

        configuration = requestedConfiguration;

        configuredGeneration =
                snapshot.connectionGeneration();

        configuredProvider =
                snapshot.providerType();

        configuredSessionId =
                snapshot.sessionId();

        configuredSessionName =
                snapshot.sessionName();

        return createConfiguredDto();
    }

    public synchronized LiveRaceConfigurationDto getConfiguration() {

        LiveParticipantSnapshot snapshot =
                liveParticipantService
                        .getParticipantSnapshot();

        validateConfigurationContext(snapshot);

        if (configuration == null) {

            return createUnconfiguredDto(snapshot);
        }

        return createConfiguredDto();
    }

    public synchronized boolean isConfigured() {

        return getConfiguration().configured();
    }

    public synchronized LiveRaceConfigurationDto clearConfiguration() {

        resetConfiguration();

        LiveParticipantSnapshot snapshot =
                liveParticipantService
                        .getParticipantSnapshot();

        return createUnconfiguredDto(snapshot);
    }

    private void requireLiveData(
            LiveParticipantSnapshot snapshot) {

        if (!snapshot.dataAvailable()
                || snapshot.connectionStatus()
                != ConnectionStatus.CONNECTED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Live timing data is unavailable"
            );
        }

        if (snapshot.participants().isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No live participants are available"
            );
        }
    }

    private void validateConfiguration(
            LiveRaceConfiguration requested,
            List<LiveParticipantDto> participants) {

        validatePitLaneCount(
                requested.pitLaneCount()
        );

        validatePitTime(
                requested.minPitSeconds()
        );

        validateStintTimes(

                requested.minStintMinutes(),

                requested.maxStintMinutes()
        );

        validateMinimumPitStops(
                requested.minimumPitStops()
        );

        validateInitialPitKarts(

                requested.pitLaneCount(),

                requested.initialPitKarts(),

                participants
        );
    }

    private void validatePitLaneCount(
            Integer pitLaneCount) {

        if (pitLaneCount == null
                || pitLaneCount < 1
                || pitLaneCount > 10) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Pit lane count must be between 1 and 10"
            );
        }
    }

    private void validatePitTime(
            Integer minPitSeconds) {

        if (minPitSeconds == null
                || minPitSeconds <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum pit time must be positive"
            );
        }
    }

    private void validateStintTimes(
            Integer minStintMinutes,
            Integer maxStintMinutes) {

        if (minStintMinutes != null
                && minStintMinutes <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum stint time must be positive"
            );
        }

        if (maxStintMinutes != null
                && maxStintMinutes <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum stint time must be positive"
            );
        }

        if (minStintMinutes != null
                && maxStintMinutes != null
                && minStintMinutes > maxStintMinutes) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum stint cannot exceed maximum stint"
            );
        }
    }

    private void validateMinimumPitStops(
            Integer minimumPitStops) {

        if (minimumPitStops != null
                && minimumPitStops < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Minimum pit stops cannot be negative"
            );
        }
    }

    private void validateInitialPitKarts(

            int pitLaneCount,

            List<List<Integer>> initialPitKarts,

            List<LiveParticipantDto> participants) {

        if (initialPitKarts == null
                || initialPitKarts.size()
                != pitLaneCount) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Initial pit lanes must match the configured lane count"
            );
        }

        Set<Integer> activeKartNumbers =
                new HashSet<>();

        for (LiveParticipantDto participant : participants) {

            Integer kartNumber =
                    participant.kartNumber();

            if (kartNumber == null) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "A participant has an unknown kart number"
                );
            }

            if (!activeKartNumbers.add(kartNumber)) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Duplicate active kart numbers reported by provider"
                );
            }
        }

        Set<Integer> pitKartNumbers =
                new HashSet<>();

        for (List<Integer> lane : initialPitKarts) {

            if (lane == null || lane.isEmpty()) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Each pit lane must contain at least one kart"
                );
            }

            for (Integer kartNumber : lane) {

                if (kartNumber == null
                        || kartNumber <= 0) {

                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Pit kart numbers must be positive"
                    );
                }

                if (activeKartNumbers.contains(kartNumber)) {

                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Kart " + kartNumber
                                    + " is already assigned to a participant"
                    );
                }

                if (!pitKartNumbers.add(kartNumber)) {

                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Duplicate pit kart number: "
                                    + kartNumber
                    );
                }
            }
        }
    }

    private void validateConfigurationContext(
            LiveParticipantSnapshot snapshot) {

        if (configuration == null) {

            return;
        }

        boolean connectionChanged =
                configuredGeneration
                        != snapshot.connectionGeneration();

        boolean providerChanged =
                configuredProvider
                        != snapshot.providerType();

        if (connectionChanged || providerChanged) {

            resetConfiguration();

            return;
        }

        if (!snapshot.dataAvailable()) {

            return;
        }

        boolean sessionIdChanged =
                configuredSessionId != null
                        && snapshot.sessionId() != null
                        && !Objects.equals(
                        configuredSessionId,
                        snapshot.sessionId()
                );

        boolean sessionNameChanged =
                (configuredSessionId == null
                        || snapshot.sessionId() == null)
                        && configuredSessionName != null
                        && snapshot.sessionName() != null
                        && !Objects.equals(
                        configuredSessionName,
                        snapshot.sessionName()
                );

        if (sessionIdChanged || sessionNameChanged) {

            resetConfiguration();

            return;
        }

        if (configuredSessionId == null
                && snapshot.sessionId() != null) {

            configuredSessionId =
                    snapshot.sessionId();
        }

        if (snapshot.sessionName() != null) {

            configuredSessionName =
                    snapshot.sessionName();
        }
    }

    private LiveRaceConfigurationDto createConfiguredDto() {

        return new LiveRaceConfigurationDto(

                true,

                configuredGeneration,

                configuredProvider,

                configuredSessionId,

                configuredSessionName,

                configuration
        );
    }

    private LiveRaceConfigurationDto createUnconfiguredDto(
            LiveParticipantSnapshot snapshot) {

        return new LiveRaceConfigurationDto(

                false,

                snapshot.connectionGeneration(),

                snapshot.providerType(),

                snapshot.sessionId(),

                snapshot.sessionName(),

                null
        );
    }

    private void resetConfiguration() {

        configuration = null;

        configuredGeneration = -1;

        configuredProvider = null;

        configuredSessionId = null;

        configuredSessionName = null;
    }
}