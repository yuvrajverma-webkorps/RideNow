package com.ridenow.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private JwtService service;

    @BeforeEach
    void setup() {
        service = new JwtService();
        ReflectionTestUtils.setField(service,
                "secretKey",
                Base64.getEncoder().encodeToString("a sufficiently long test signing key that is at least 32 bytes".getBytes(
                        StandardCharsets.UTF_8)));
        ReflectionTestUtils.setField(service, "jwtExpiration", 60_000L);
    }

    @Test
    void generatedTokenContainsExpectedClaimsAndSubject() {
        UUID id = UUID.randomUUID();
        var claims = service.extractAllClaims(service.generateToken(id, "user@example.com", "PASSENGER"));
        assertEquals(id.toString(), claims.getSubject());
        assertEquals("user@example.com", claims.get("email"));
        assertEquals("PASSENGER", claims.get("role"));
        assertTrue(claims.getExpiration().after(claims.getIssuedAt()));
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        String token = service.generateToken(UUID.randomUUID(), "a@b.com", "ADMIN");
        ReflectionTestUtils.setField(service,
                "secretKey",
                Base64.getEncoder().encodeToString("a different long signing key used for invalid token checking".getBytes(
                        StandardCharsets.UTF_8)));
        assertThrows(JwtException.class, () -> service.extractAllClaims(token));
    }
}
