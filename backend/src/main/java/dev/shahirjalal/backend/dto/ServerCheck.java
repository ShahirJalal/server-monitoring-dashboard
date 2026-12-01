package dev.shahirjalal.backend.dto;

/** One row of the "Server health checks" panel. */
public record ServerCheck(String key, Severity severity, String title, String detail) {

    /** Declared worst-first, so sorting by severity puts problems at the top. */
    public enum Severity { BAD, WARN, OK }
}
