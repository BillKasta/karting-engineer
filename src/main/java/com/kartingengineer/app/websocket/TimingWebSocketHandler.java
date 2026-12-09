package com.kartingengineer.app.websocket;

import com.kartingengineer.app.dto.*;
import com.kartingengineer.app.model.Race;
import com.kartingengineer.app.service.*;
import com.kartingengineer.app.simulation.RaceSimulationEngine;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TimingWebSocketHandler
        extends TextWebSocketHandler {

    private final Set<WebSocketSession> sessions =
            ConcurrentHashMap.newKeySet();

    private final SimulationService simulationService;

    private final TimingProviderManager
            timingProviderManager;

    private final TimingService timingService;

    private final RaceConfigurationService
            raceConfigurationService;

    private final PitLaneService pitLaneService;

    private final MyTeamService myTeamService;

    private final PitTimerService pitTimerService;

    private final PitStopCounterService
            pitStopCounterService;

    private final StintMonitoringService
            stintMonitoringService;

    private final StintWarningService
            stintWarningService;

    private final JsonMapper jsonMapper;

    public TimingWebSocketHandler(
            SimulationService simulationService,
            TimingProviderManager timingProviderManager,
            TimingService timingService,
            RaceConfigurationService raceConfigurationService,
            PitLaneService pitLaneService,
            MyTeamService myTeamService,
            PitTimerService pitTimerService,
            PitStopCounterService pitStopCounterService,
            StintMonitoringService stintMonitoringService,
            StintWarningService stintWarningService,
            JsonMapper jsonMapper) {

        this.simulationService = simulationService;

        this.timingProviderManager =
                timingProviderManager;

        this.timingService = timingService;

        this.raceConfigurationService =
                raceConfigurationService;

        this.pitLaneService = pitLaneService;

        this.myTeamService = myTeamService;

        this.pitTimerService = pitTimerService;

        this.pitStopCounterService =
                pitStopCounterService;

        this.stintMonitoringService =
                stintMonitoringService;

        this.stintWarningService =
                stintWarningService;

        this.jsonMapper = jsonMapper;
    }

    @Override
    public void afterConnectionEstablished(
            WebSocketSession session) {

        sessions.add(session);
    }

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status) {

        sessions.remove(session);
    }

    @Scheduled(fixedDelay = 200)
    public void broadcastTiming() {

        if (sessions.isEmpty()) {
            return;
        }

        RaceSimulationEngine engine =
                simulationService.getEngine();

        TimingSnapshot snapshot;

        synchronized (engine) {

            StintStatusDto stintStatus =
                    stintMonitoringService.getMyTeamStint();

            List<StintWarningDto> stintWarnings =
                    stintWarningService.getMyTeamWarnings();

            PitTimerDto pitTimer =
                    pitTimerService.getPitTimer();

            PitStopCounterDto pitStopCounter =
                    pitStopCounterService.getPitStopCounter();

            TimingProviderManager.RaceData raceData =
                    timingProviderManager.getRaceData();

            Race race = raceData.race();

            List<TimingRow> standings =
                    timingService.calculateStandings(
                            race,
                            raceData.laps()
                    );

            snapshot = new TimingSnapshot(

                    race,

                    standings,

                    engine.getSimulationSpeed(),

                    raceConfigurationService.getConfiguration(),

                    pitLaneService.getPitLanes(),

                    myTeamService.getMyTeam(),

                    pitTimer,

                    pitStopCounter,

                    stintStatus,

                    stintWarnings
            );
        }

        String json =
                jsonMapper.writeValueAsString(snapshot);

        TextMessage message = new TextMessage(json);

        for (WebSocketSession session : sessions) {

            if (!session.isOpen()) {

                sessions.remove(session);

                continue;
            }

            try {

                session.sendMessage(message);

            } catch (IOException exception) {

                sessions.remove(session);

                try {

                    session.close();

                } catch (IOException ignored) {
                }
            }
        }
    }
}