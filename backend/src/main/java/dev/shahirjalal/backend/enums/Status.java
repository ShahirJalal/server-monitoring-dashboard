package dev.shahirjalal.backend.enums;

public enum Status {
    RUNNING,
    /** Reachable, but the HTTP health check returned a non-2xx/3xx response or was slow. */
    DEGRADED,
    STOPPED,
    /** Default state for an application that hasn't been health-checked yet. */
    UNKNOWN
}
