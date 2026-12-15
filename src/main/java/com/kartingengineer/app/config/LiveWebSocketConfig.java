package com.kartingengineer.app.config;

import com.kartingengineer.app.websocket.LiveTimingWebSocketHandler;

import org.springframework.context.annotation.Configuration;

import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class LiveWebSocketConfig
        implements WebSocketConfigurer {

    private final LiveTimingWebSocketHandler
            liveTimingWebSocketHandler;

    public LiveWebSocketConfig(
            LiveTimingWebSocketHandler liveTimingWebSocketHandler) {

        this.liveTimingWebSocketHandler =
                liveTimingWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(
            WebSocketHandlerRegistry registry) {

        registry.addHandler(
                liveTimingWebSocketHandler,
                "/ws/live-timing"
        );
    }
}