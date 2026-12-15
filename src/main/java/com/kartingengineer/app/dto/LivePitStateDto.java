package com.kartingengineer.app.dto;

import com.kartingengineer.app.model.LivePitStop;

import java.util.List;

public record LivePitStateDto(

        boolean configured,

        boolean dataAvailable,

        long connectionGeneration,

        String sessionId,

        List<LivePitLaneDto> pitLanes,

        List<LivePitStop> activePitStops,

        int completedPitStops

) {

    public LivePitStateDto {

        pitLanes = List.copyOf(pitLanes);

        activePitStops = List.copyOf(activePitStops);
    }
}