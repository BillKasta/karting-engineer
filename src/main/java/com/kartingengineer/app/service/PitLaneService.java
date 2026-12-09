package com.kartingengineer.app.service;

import com.kartingengineer.app.dto.PitKartDto;
import com.kartingengineer.app.dto.PitLaneDto;
import com.kartingengineer.app.model.Kart;
import com.kartingengineer.app.model.PitLane;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.model.RaceConfiguration;
import com.kartingengineer.app.model.Team;
import com.kartingengineer.app.provider.TimingDataProvider;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@Service
public class PitLaneService {

    private static final long RANDOM_SEED = 42L;

    private static final int MIN_PACE_OFFSET = -500;

    private static final int MAX_PACE_OFFSET = 500;

    private final TimingProviderManager timingProviderManager;

    private final RaceConfigurationService raceConfigurationService;

    private final Map<Integer, Kart> allKarts =
            new LinkedHashMap<>();

    private final List<PitLane> pitLanes =
            new ArrayList<>();

    private RaceConfiguration initializedConfiguration;

    private Random random = new Random(RANDOM_SEED);

    public PitLaneService(
            TimingProviderManager timingProviderManager,
            RaceConfigurationService raceConfigurationService) {

        this.timingProviderManager = timingProviderManager;

        this.raceConfigurationService = raceConfigurationService;
    }

    private void ensureInitialized() {

        RaceConfiguration configuration =
                raceConfigurationService.getConfiguration();

        if (configuration == null) {

            clearState();

            return;
        }

        if (configuration == initializedConfiguration) {

            return;
        }

        initialize(configuration);
    }

    private void initialize(
            RaceConfiguration configuration) {

        clearState();

        random = new Random(RANDOM_SEED);

        Race race = timingProviderManager
                .getActiveProvider()
                .getRace();

        for (Team team : race.getTeams()) {

            createKart(team.getKartNumber());
        }

        List<List<Integer>> initialPitKarts =
                configuration.initialPitKarts();

        for (int i = 0; i < configuration.pitLaneCount(); i++) {

            PitLane pitLane = new PitLane(i + 1);

            List<Integer> kartNumbers =
                    initialPitKarts.get(i);

            for (Integer kartNumber : kartNumbers) {

                Kart kart = createKart(kartNumber);

                pitLane.addKart(kart);
            }

            pitLanes.add(pitLane);
        }

        initializedConfiguration = configuration;
    }

    private Kart createKart(int kartNumber) {

        if (allKarts.containsKey(kartNumber)) {

            throw new IllegalStateException(
                    "Duplicate kart: " + kartNumber
            );
        }

        long paceOffset = random.nextInt(
                MAX_PACE_OFFSET - MIN_PACE_OFFSET + 1
        ) + MIN_PACE_OFFSET;

        Kart kart = new Kart(
                kartNumber,
                paceOffset
        );

        allKarts.put(kartNumber, kart);

        return kart;
    }

    private void clearState() {

        allKarts.clear();

        pitLanes.clear();

        initializedConfiguration = null;
    }

    public List<PitLaneDto> getPitLanes() {

        TimingDataProvider provider =
                timingProviderManager.getActiveProvider();

        synchronized (timingProviderManager.getRaceLock()) {

            ensureInitialized();

            return pitLanes.stream()
                    .map(this::convertToDto)
                    .toList();
        }
    }

    private PitLaneDto convertToDto(PitLane pitLane) {

        List<PitKartDto> karts = pitLane.getKarts()
                .stream()

                .map(kart -> new PitKartDto(

                        kart.getKartNumber(),

                        kart.getLastBestLapMillis(),

                        kart.getLastAverageLapMillis()
                ))

                .toList();

        return new PitLaneDto(

                pitLane.getLaneNumber(),

                karts
        );
    }

    PitLane getLaneForSwap(int laneNumber) {

        ensureInitialized();

        if (laneNumber < 1
                || laneNumber > pitLanes.size()) {

            throw new IllegalArgumentException(
                    "Invalid pit lane: " + laneNumber
            );
        }

        return pitLanes.get(laneNumber - 1);
    }

    Kart getKartForSwap(int kartNumber) {

        ensureInitialized();

        Kart kart = allKarts.get(kartNumber);

        if (kart == null) {

            throw new IllegalArgumentException(
                    "Kart not found: " + kartNumber
            );
        }

        return kart;
    }

    boolean isKartInPit(int kartNumber) {

        ensureInitialized();

        return pitLanes.stream()

                .flatMap(lane -> lane.getKarts().stream())

                .anyMatch(kart ->
                        kart.getKartNumber() == kartNumber
                );
    }

    public int getTotalKartCount() {

        synchronized (timingProviderManager.getRaceLock()) {

            ensureInitialized();

            return allKarts.size();
        }
    }

    public int getPitKartCount() {

        synchronized (timingProviderManager.getRaceLock()) {

            ensureInitialized();

            return pitLanes.stream()
                    .mapToInt(PitLane::getKartCount)
                    .sum();
        }
    }

    public int getTrackKartCount() {

        synchronized (timingProviderManager.getRaceLock()) {

            ensureInitialized();

            int pitKartCount = pitLanes.stream()
                    .mapToInt(PitLane::getKartCount)
                    .sum();

            return allKarts.size() - pitKartCount;
        }
    }

    public long getKartPaceOffset(int kartNumber) {

        synchronized (timingProviderManager.getRaceLock()) {

            Kart kart = getKartForSwap(kartNumber);

            return kart.getPaceOffsetMillis();
        }
    }
}