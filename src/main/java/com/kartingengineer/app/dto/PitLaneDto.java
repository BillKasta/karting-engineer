package com.kartingengineer.app.dto;

import java.util.List;

public record PitLaneDto(

        int laneNumber,

        List<PitKartDto> karts

) {
}
