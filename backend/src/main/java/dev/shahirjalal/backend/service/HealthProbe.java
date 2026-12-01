package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.entity.ApplicationEntity;

/**
 * Checks one application and reports what it saw. An interface so HealthCheckService
 * can be unit tested without opening real sockets.
 */
public interface HealthProbe {

    ProbeResult probe(String host, ApplicationEntity application);
}
