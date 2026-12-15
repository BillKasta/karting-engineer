package com.kartingengineer.app.model;

import java.util.List;

public record LiveRaceConfiguration(

        Integer pitLaneCount,

        Integer minStintMinutes,

        Integer maxStintMinutes,

        Integer minPitSeconds,

        Integer minimumPitStops,

        List<List<Integer>> initialPitKarts

) {

    public LiveRaceConfiguration {

        if (initialPitKarts != null) {

            initialPitKarts = initialPitKarts.stream()

                    .map(lane ->
                            lane == null
                                    ? null
                                    : java.util.Collections
                                    .unmodifiableList(
                                            new java.util.ArrayList<>(lane)
                                    )
                    )

                    .toList();
        }
    }
}