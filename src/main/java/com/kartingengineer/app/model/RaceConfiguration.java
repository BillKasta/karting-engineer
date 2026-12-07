package com.kartingengineer.app.model;

import java.util.List;

public record RaceConfiguration(

        Integer pitLaneCount,

        Integer minStintMinutes,

        Integer maxStintMinutes,

        Integer minPitSeconds,

        Integer minimumPitStops,

        Boolean automaticKartGeneration,

        List<List<Integer>> initialPitKarts

) {
}