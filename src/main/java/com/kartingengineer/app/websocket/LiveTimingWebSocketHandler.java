package com.kartingengineer.app.websocket;

import com.kartingengineer.app.dto.LiveDashboardSnapshot;

import com.kartingengineer.app.service.LiveDashboardService;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LiveTimingWebSocketHandler
        extends TextWebSocketHandler {

    private final Set<WebSocketSession> sessions =
            ConcurrentHashMap.newKeySet();

    private final LiveDashboardService dashboardService;

    private final JsonMapper jsonMapper;

    public LiveTimingWebSocketHandler(

            LiveDashboardService dashboardService,

            JsonMapper jsonMapper) {

        this.dashboardService = dashboardService;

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

    @Override
    public void handleTransportError(

            WebSocketSession session,

            Throwable exception) {

        removeSession(session);
    }

    @Scheduled(fixedDelay = 500)
    public void broadcastLiveTiming() {

        if (sessions.isEmpty()) {

            return;
        }

        Optional<LiveDashboardSnapshot> snapshot =
                dashboardService.getDashboardSnapshot();

        if (snapshot.isEmpty()) {

            return;
        }

        String json =
                jsonMapper.writeValueAsString(
                        snapshot.get()
                );

        TextMessage message =
                new TextMessage(json);

        for (WebSocketSession session : sessions) {

            if (!session.isOpen()) {

                sessions.remove(session);

                continue;
            }

            try {

                session.sendMessage(message);

            } catch (IOException | RuntimeException exception) {

                removeSession(session);
            }
        }
    }

    private void removeSession(
            WebSocketSession session) {

        sessions.remove(session);

        try {

            if (session.isOpen()) {

                session.close(
                        CloseStatus.SERVER_ERROR
                );
            }

        } catch (IOException ignored) {

        }
    }
}