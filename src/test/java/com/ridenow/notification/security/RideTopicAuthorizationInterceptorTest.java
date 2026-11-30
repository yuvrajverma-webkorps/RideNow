package com.ridenow.notification.security;

import com.ridenow.ride.repository.RideRepository;
import com.ridenow.security.JwtService;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RideTopicAuthorizationInterceptorTest {
    private final MessageChannel channel = mock(MessageChannel.class);

    @Test
    void connectRequiresAndUsesBearerJwt() {
        JwtService jwt = mock(JwtService.class);
        RideRepository rides = mock(RideRepository.class);
        Claims claims = mock(Claims.class);
        UUID user = UUID.randomUUID();
        when(jwt.extractAllClaims("valid")).thenReturn(claims);
        when(claims.getSubject()).thenReturn(user.toString());
        when(claims.get("role", String.class)).thenReturn("PASSENGER");
        RideTopicAuthorizationInterceptor interceptor = new RideTopicAuthorizationInterceptor(jwt, rides);
        StompHeaderAccessor accessor = accessor(StompCommand.CONNECT);
        accessor.addNativeHeader("Authorization", "Bearer valid");
        interceptor.preSend(message(accessor), channel);
        assertEquals(user.toString(), accessor.getUser().getName());
        StompHeaderAccessor missing = accessor(StompCommand.CONNECT);
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(missing), channel));
    }

    @Test
    void subscriptionsRequireRideParticipationAndPrivateRideQueue() {
        JwtService jwt = mock(JwtService.class);
        RideRepository rides = mock(RideRepository.class);
        RideTopicAuthorizationInterceptor interceptor = new RideTopicAuthorizationInterceptor(jwt, rides);
        UUID user = UUID.randomUUID(), ride = UUID.randomUUID();
        StompHeaderAccessor allowed = accessor(StompCommand.SUBSCRIBE);
        allowed.setUser(new UsernamePasswordAuthenticationToken(user.toString(), null));
        allowed.setDestination("/user/queue/rides/" + ride);
        when(rides.isRideParticipant(ride, user)).thenReturn(true);
        interceptor.preSend(message(allowed), channel);
        verify(rides).isRideParticipant(ride, user);
        StompHeaderAccessor denied = accessor(StompCommand.SUBSCRIBE);
        denied.setUser(new UsernamePasswordAuthenticationToken(user.toString(), null));
        denied.setDestination("/user/queue/rides/" + ride);
        when(rides.isRideParticipant(ride, user)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(denied), channel));
    }

    @Test
    void deniesMalformedTopicsUnconnectedSubscribeAndClientPublish() {
        RideTopicAuthorizationInterceptor interceptor = new RideTopicAuthorizationInterceptor(mock(JwtService.class),
                mock(RideRepository.class));
        StompHeaderAccessor unconnected = accessor(StompCommand.SUBSCRIBE);
        unconnected.setDestination("/user/queue/rides/" + UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(unconnected), channel));
        StompHeaderAccessor malformed = accessor(StompCommand.SUBSCRIBE);
        malformed.setUser(new UsernamePasswordAuthenticationToken(UUID.randomUUID().toString(), null));
        malformed.setDestination("/user/queue/rides/not-a-uuid");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(malformed), channel));
        StompHeaderAccessor send = accessor(StompCommand.SEND);
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(send), channel));
    }

    @Test
    void rejectsInvalidJwtClaimsAndMalformedParticipantIdentity() {
        JwtService jwt = mock(JwtService.class);
        RideTopicAuthorizationInterceptor interceptor = new RideTopicAuthorizationInterceptor(jwt,
                mock(RideRepository.class));
        StompHeaderAccessor noBearer = accessor(StompCommand.CONNECT);
        noBearer.addNativeHeader("Authorization", "Basic token");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(noBearer), channel));
        StompHeaderAccessor blankRole = accessor(StompCommand.CONNECT);
        blankRole.addNativeHeader("Authorization", "Bearer blank");
        Claims claims = mock(Claims.class);
        when(jwt.extractAllClaims("blank")).thenReturn(claims);
        when(claims.getSubject()).thenReturn(UUID.randomUUID().toString());
        when(claims.get("role", String.class)).thenReturn(" ");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(blankRole), channel));
        StompHeaderAccessor invalidJwt = accessor(StompCommand.CONNECT);
        invalidJwt.addNativeHeader("Authorization", "Bearer bad");
        when(jwt.extractAllClaims("bad")).thenThrow(new io.jsonwebtoken.JwtException("bad"));
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(invalidJwt), channel));
        StompHeaderAccessor nullDestination = accessor(StompCommand.SUBSCRIBE);
        nullDestination.setUser(new UsernamePasswordAuthenticationToken("user", null));
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(nullDestination), channel));
        StompHeaderAccessor nested = accessor(StompCommand.SUBSCRIBE);
        nested.setUser(new UsernamePasswordAuthenticationToken("user", null));
        nested.setDestination("/user/queue/rides/id/extra");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(nested), channel));
        StompHeaderAccessor badIdentity = accessor(StompCommand.SUBSCRIBE);
        badIdentity.setUser(new UsernamePasswordAuthenticationToken("not-a-uuid", null));
        badIdentity.setDestination("/user/queue/rides/" + UUID.randomUUID());
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message(badIdentity), channel));
    }

    @Test
    void ignoresMessagesWithoutStompCommands() {
        RideTopicAuthorizationInterceptor interceptor = new RideTopicAuthorizationInterceptor(mock(JwtService.class),
                mock(RideRepository.class));
        Message<byte[]> plain = MessageBuilder.withPayload(new byte[0]).build();
        assertSame(plain, interceptor.preSend(plain, channel));
    }

    private StompHeaderAccessor accessor(StompCommand command) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setLeaveMutable(true);
        return accessor;
    }

    private Message<byte[]> message(StompHeaderAccessor accessor) {
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
