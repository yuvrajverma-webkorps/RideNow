package com.ridenow.notification.config;

import com.ridenow.notification.security.RideTopicAuthorizationInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.SockJsServiceRegistration;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.StompWebSocketEndpointRegistration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WebSocketConfigTest {
    @Test
    void configuresBrokerEndpointOriginsAndInboundAuthorization() {
        RideTopicAuthorizationInterceptor interceptor = mock(RideTopicAuthorizationInterceptor.class);
        WebSocketConfig config = new WebSocketConfig(interceptor, " http://localhost:3000, https://app.example.com ");
        MessageBrokerRegistry broker = mock(MessageBrokerRegistry.class);
        config.configureMessageBroker(broker);
        verify(broker).enableSimpleBroker("/queue");
        verify(broker).setApplicationDestinationPrefixes("/app");

        StompEndpointRegistry endpoints = mock(StompEndpointRegistry.class);
        StompWebSocketEndpointRegistration endpoint = mock(StompWebSocketEndpointRegistration.class);
        when(endpoints.addEndpoint("/ws")).thenReturn(endpoint);
        when(endpoint.setAllowedOriginPatterns(any(String[].class))).thenReturn(endpoint);
        when(endpoint.withSockJS()).thenReturn(mock(SockJsServiceRegistration.class));
        config.registerStompEndpoints(endpoints);
        verify(endpoint).setAllowedOriginPatterns("http://localhost:3000", "https://app.example.com");
        verify(endpoint).withSockJS();

        ChannelRegistration channel = mock(ChannelRegistration.class);
        config.configureClientInboundChannel(channel);
        verify(channel).interceptors(interceptor);
    }
}
