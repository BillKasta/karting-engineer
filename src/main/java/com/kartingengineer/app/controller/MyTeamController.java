package com.kartingengineer.app.controller;

import com.kartingengineer.app.dto.MyTeamDto;
import com.kartingengineer.app.dto.PitTimerDto;
import com.kartingengineer.app.service.MyTeamService;
import com.kartingengineer.app.service.PitTimerService;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/my-team")
public class MyTeamController {

    private final MyTeamService myTeamService;

    private final PitTimerService pitTimerService;

    public MyTeamController(
            MyTeamService myTeamService,
            PitTimerService pitTimerService) {

        this.myTeamService = myTeamService;

        this.pitTimerService = pitTimerService;
    }

    @PostMapping("/select/{teamId}")
    public MyTeamDto selectTeam(

            @PathVariable("teamId") int teamId) {

        return myTeamService.selectTeam(teamId);
    }

    @GetMapping
    public MyTeamDto getMyTeam() {

        return myTeamService.getMyTeam();
    }

    @DeleteMapping
    public MyTeamDto clearSelection() {

        myTeamService.clearSelection();

        return myTeamService.getMyTeam();
    }

    @GetMapping("/pit-timer")
    public PitTimerDto getPitTimer() {

        return pitTimerService.getPitTimer();
    }
}
