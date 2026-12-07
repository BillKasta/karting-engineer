package com.kartingengineer.app.config;

import com.kartingengineer.app.websocket.TimingWebSocketHandler;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final TimingWebSocketHandler timingHandler;

    public WebSocketConfig(
            TimingWebSocketHandler timingHandler) {

        this.timingHandler = timingHandler;
    }

    @Override
    public void registerWebSocketHandlers(
            WebSocketHandlerRegistry registry) {

        registry.addHandler(timingHandler, "/ws/timing");
    }
}
