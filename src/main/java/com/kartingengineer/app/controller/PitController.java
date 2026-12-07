package com.kartingengineer.app.controller;

import com.kartingengineer.app.model.PitStop;
import com.kartingengineer.app.service.PitService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pits")
public class PitController {

    private final PitService pitService;

    public PitController(PitService pitService) {

        this.pitService = pitService;
    }

    @PostMapping("/stop/{teamId}/{laneNumber}")
    public PitStop performPitStop(

            @PathVariable("teamId") int teamId,

            @PathVariable("laneNumber") int laneNumber) {

        return pitService.performPitStop(
                teamId,
                laneNumber
        );
    }

    @GetMapping("/history")
    public List<PitStop> getPitStopHistory() {

        return pitService.getPitStopHistory();
    }

    @GetMapping("/active/{teamId}")
    public ResponseEntity<PitStop> getActivePitStop(

            @PathVariable("teamId") int teamId) {

        PitStop pitStop =
                pitService.getActivePitStop(teamId);

        if (pitStop == null) {

            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(pitStop);
    }
}