package dev.shahirjalal.backend.dto;

import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.enums.Status;

import java.time.Instant;

/**
 * What a visitor who isn't logged in gets for an application: only the fields the
 * public pages show. Ports, health check paths and healthy status codes stay
 * admin-only, since together they describe how the server is laid out.
 */
public record PublicApplicationView(
        Long id,
        String name,
        String description,
        String url,
        Status status,
        Integer lastResponseMs,
        Instant lastCheckedAt,
        Instant lastStatusChangeAt) {

    public static PublicApplicationView of(ApplicationEntity application) {
        return new PublicApplicationView(
                application.getId(),
                application.getName(),
                application.getDescription(),
                application.getUrl(),
                application.getStatus(),
                application.getLastResponseMs(),
                application.getLastCheckedAt(),
                application.getLastStatusChangeAt());
    }
}
