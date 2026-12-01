package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.enums.Status;

/**
 * Outcome of a single health check.
 *
 * @param status     RUNNING, DEGRADED or STOPPED (never UNKNOWN)
 * @param responseMs how long the check took, or null when nothing answered
 * @param detail     short human-readable explanation, e.g. "HTTP 503 in 2410ms"
 */
public record ProbeResult(Status status, Integer responseMs, String detail) {
}
