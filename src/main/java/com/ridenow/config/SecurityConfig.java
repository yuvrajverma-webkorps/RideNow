
package com.ridenow.config;

import com.ridenow.security.JwtAuthenticationFilter;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(exception ->
                        exception.authenticationEntryPoint(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)
                        )
                )

                .authorizeHttpRequests(auth -> auth

                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()

                        // Public APIs
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/passengers/register",
                                "/api/v1/auth/login",
                                "/api/v1/drivers/register",
                                "/api/v1/fares/estimate"
                        ).permitAll()

                        .requestMatchers(
                                "/api/v1/welcome",
                                "/actuator/health",
                                "/ws",
                                "/ws/**",
                                "/error"
                        ).permitAll()

                        // Passenger APIs
                        .requestMatchers("/api/v1/passengers/**")
                        .hasRole("PASSENGER")

                        .requestMatchers("/api/v1/users/**")
                        .hasRole("PASSENGER")

                        // Driver ride lifecycle APIs
                        .requestMatchers("/api/v1/drivers/rides/**")
                        .hasRole("DRIVER")

                        // Passenger ride cancellation
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/rides/*/cancel"
                        ).hasRole("PASSENGER")

                        // Passenger ride history
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/rides/*/history"
                        ).hasRole("PASSENGER")

                        // Other passenger ride APIs
                        .requestMatchers("/api/v1/rides/**")
                        .hasRole("PASSENGER")

                        // Nearby driver search
                        .requestMatchers("/api/v1/matching/nearby")
                        .hasRole("PASSENGER")

                        // Passenger starts matching
                        .requestMatchers("/api/v1/matching/rides/**")
                        .hasRole("PASSENGER")

                        // Driver receives and responds to offers
                        .requestMatchers("/api/v1/matching/offers/**")
                        .hasRole("DRIVER")

                        // Driver location APIs
                        .requestMatchers("/api/v1/drivers/location/**")
                        .hasRole("DRIVER")

                        // Other driver APIs
                        .requestMatchers("/api/v1/drivers/**")
                        .hasRole("DRIVER")

                        // Admin APIs
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("ADMIN")

                        // All remaining APIs require authentication
                        .anyRequest().authenticated()
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }
}
