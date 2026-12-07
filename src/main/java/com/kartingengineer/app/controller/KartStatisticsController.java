package com.kartingengineer.app.controller;

import com.kartingengineer.app.model.KartStint;
import com.kartingengineer.app.service.KartStatisticsService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/karts")
public class KartStatisticsController {

    private final KartStatisticsService
            kartStatisticsService;

    public KartStatisticsController(
            KartStatisticsService kartStatisticsService) {

        this.kartStatisticsService =
                kartStatisticsService;
    }

    @GetMapping("/{kartNumber}/history")
    public List<KartStint> getKartHistory(

            @PathVariable("kartNumber")
            int kartNumber) {

        return kartStatisticsService

                .getKartStintHistory(kartNumber);
    }

    @GetMapping("/{kartNumber}/last-stint")
    public ResponseEntity<KartStint> getLastStint(

            @PathVariable("kartNumber")
            int kartNumber) {

        KartStint lastStint =
                kartStatisticsService.getLastKartStint(
                        kartNumber
                );

        if (lastStint == null) {

            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(lastStint);
    }
}
