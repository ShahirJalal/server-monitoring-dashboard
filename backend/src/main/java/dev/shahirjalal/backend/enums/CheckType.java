package dev.shahirjalal.backend.enums;

/** How HealthCheckService decides whether an application is up. */
public enum CheckType {
    /** Something is listening on the port. Can only tell RUNNING from STOPPED. */
    TCP,
    /** GET http://host:port/healthPath. Can also detect DEGRADED (error or slow response). */
    HTTP
}
