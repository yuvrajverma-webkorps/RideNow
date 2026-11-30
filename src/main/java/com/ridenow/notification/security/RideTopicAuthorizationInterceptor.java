package com.ridenow.notification.security;

import com.ridenow.ride.repository.RideRepository;
import com.ridenow.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class RideTopicAuthorizationInterceptor implements ChannelInterceptor {

    private static final String RIDE_DESTINATION_PREFIX = "/user/queue/rides/";

    private final JwtService jwtService;
    private final RideRepository rideRepository;

    public RideTopicAuthorizationInterceptor(
            JwtService jwtService,
            RideRepository rideRepository) {
        this.jwtService = jwtService;
        this.rideRepository = rideRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(
                message,
                StompHeaderAccessor.class
        );

        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticate(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeRideSubscription(accessor);
        } else if (StompCommand.SEND.equals(accessor.getCommand())) {
            throw new AccessDeniedException("Clients cannot publish ride updates");
        }

        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new AccessDeniedException("A bearer token is required");
        }

        try {
            Claims claims = jwtService.extractAllClaims(authorization.substring(7));
            String userId = claims.getSubject();
            String role = claims.get("role", String.class);
            if (userId == null || role == null || role.isBlank()) {
                throw new AccessDeniedException("Invalid bearer token");
            }

            accessor.setUser(new UsernamePasswordAuthenticationToken(
                    userId,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role))
            ));
        } catch (JwtException | IllegalArgumentException exception) {
            throw new AccessDeniedException("Invalid or expired bearer token");
        }
    }

    private void authorizeRideSubscription(StompHeaderAccessor accessor) {
        if (accessor.getUser() == null) {
            throw new AccessDeniedException("Connect with a bearer token first");
        }

        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(RIDE_DESTINATION_PREFIX)) {
            throw new AccessDeniedException("Only private ride update queues are available");
        }

        String rideIdText = destination.substring(RIDE_DESTINATION_PREFIX.length());
        if (rideIdText.isBlank() || rideIdText.contains("/")) {
            throw new AccessDeniedException("Invalid ride topic");
        }

        UUID rideId;
        try {
            rideId = UUID.fromString(rideIdText);
        } catch (IllegalArgumentException exception) {
            throw new AccessDeniedException("Invalid ride topic");
        }

        UUID userId;
        try {
            userId = UUID.fromString(accessor.getUser().getName());
        } catch (IllegalArgumentException exception) {
            throw new AccessDeniedException("Invalid authenticated user");
        }

        if (!rideRepository.isRideParticipant(rideId, userId)) {
            throw new AccessDeniedException("You cannot subscribe to this ride");
        }
    }
}
