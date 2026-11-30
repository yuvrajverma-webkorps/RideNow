package com.ridenow.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bearerTokenAuthenticatesAndContinuesRequest()
            throws Exception {
        JwtService jwt = mock(JwtService.class);
        Claims claims = mock(Claims.class);
        when(jwt.extractAllClaims("token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("user-123");
        when(claims.get("role", String.class)).thenReturn("DRIVER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/drivers/me");
        request.setServletPath("/api/v1/drivers/me");
        request.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        new JwtAuthenticationFilter(jwt).doFilter(request, response, chain);
        assertEquals("user-123", SecurityContextHolder.getContext().getAuthentication().getName());
        assertTrue(SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(
                "ROLE_DRIVER")));
        verify(chain).doFilter(request, response);
    }

    @Test
    void invalidTokenReturnsUnauthorizedAndStopsChain()
            throws Exception {
        JwtService jwt = mock(JwtService.class);
        when(jwt.extractAllClaims("bad")).thenThrow(new io.jsonwebtoken.JwtException("bad"));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        request.setServletPath("/api/v1/users/me");
        request.addHeader("Authorization", "Bearer bad");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        new JwtAuthenticationFilter(jwt).doFilter(request, response, chain);
        assertEquals(401, response.getStatus());
        verifyNoInteractions(chain);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void publicEndpointsSkipTokenParsing()
            throws Exception {
        JwtService jwt = mock(JwtService.class);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setServletPath("/api/v1/auth/login");
        request.addHeader("Authorization", "Bearer invalid");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        new JwtAuthenticationFilter(jwt).doFilter(request, response, chain);
        verifyNoInteractions(jwt);
        verify(chain).doFilter(request, response);
    }
}
