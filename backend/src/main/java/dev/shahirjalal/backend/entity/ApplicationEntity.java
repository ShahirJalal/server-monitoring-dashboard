package dev.shahirjalal.backend.entity;

import dev.shahirjalal.backend.enums.CheckType;
import dev.shahirjalal.backend.enums.Status;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApplicationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String description;

    /** Where people open the app, e.g. "https://bank.shahirjalal.com". Display only. */
    private String url;

    /**
     * Whether visitors who aren't logged in can see this app. Nullable for rows that
     * predate the column; null counts as private. Use {@link #shownPublicly()}.
     */
    private Boolean publicVisible;

    @Column(nullable = false)
    private Integer port;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private Status status = Status.UNKNOWN;

    /**
     * Nullable on purpose: rows created before this column existed get null from
     * ddl-auto=update (Postgres can't add a NOT NULL column to a populated table
     * without a default), and null is treated as TCP. Use {@link #effectiveCheckType()}.
     */
    @Enumerated(EnumType.STRING)
    private CheckType checkType;

    /** Path requested by HTTP checks, e.g. "/" or "/api/health". Ignored for TCP. */
    private String healthPath;

    /**
     * HTTP status codes that count as healthy, comma-separated (e.g. "401,403").
     * Null means any 2xx/3xx. Lets a check hit a backend route that answers
     * "unauthorized" to anonymous requests: a 401 proves the backend is alive,
     * while a 502 from the frontend's proxy means it's down.
     */
    private String healthyStatusCodes;

    /** How long the most recent check took, or null if it got no response at all. */
    private Integer lastResponseMs;

    /** Last time the automated health check ran against this application. */
    private Instant lastCheckedAt;

    /** Last time the health check observed the status actually change. */
    private Instant lastStatusChangeAt;

    public boolean shownPublicly() {
        return Boolean.TRUE.equals(publicVisible);
    }

    public CheckType effectiveCheckType() {
        return checkType == null ? CheckType.TCP : checkType;
    }
}
