package com.kartingengineer.app.dto;

import java.util.List;

public record LivePitLaneDto(

        int laneNumber,

        List<LivePitKartDto> karts

) {

    public LivePitLaneDto {

        karts = List.copyOf(karts);
    }
}