package dev.shahirjalal.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.shahirjalal.backend.exception.ApiError;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;

/**
 * Security for the public deployment (profile "public"), which only serves the
 * read-only status board. There are no accounts, sessions or writes here, so the
 * rule is simple: GETs on applications and the health check, nothing else.
 * Anything outside that answers 404, as if it didn't exist -- in this deployment
 * it doesn't (see the @Profile("!public") controllers).
 */
@Configuration
@EnableWebSecurity
@Profile("public")
public class PublicSecurityConfig {

    @Bean
    public SecurityFilterChain publicSecurityFilterChain(HttpSecurity http, ObjectMapper objectMapper) throws Exception {

        http
                // Nothing here changes state and there's no session to ride, so CSRF has nothing to protect.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/applications/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .anyRequest().denyAll())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) -> notFound(response, objectMapper))
                        .accessDeniedHandler((request, response, ex) -> notFound(response, objectMapper)));

        return http.build();
    }

    private static void notFound(HttpServletResponse response, ObjectMapper objectMapper) throws IOException {
        response.setStatus(404);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(ApiError.of(404, "Not Found", "Not found")));
    }
}
