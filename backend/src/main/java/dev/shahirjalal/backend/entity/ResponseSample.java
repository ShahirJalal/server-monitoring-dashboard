package dev.shahirjalal.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One response time measured by a health check. Kept for a week (see
 * ResponseTimeService#prune) to draw the response-time chart. Checks that got no
 * response at all aren't stored: they show up in status_events instead.
 */
@Entity
@Table(name = "response_samples", indexes = @Index(name = "idx_response_samples_checked_at", columnList = "checkedAt"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResponseSample {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long applicationId;

    @Column(nullable = false)
    private Instant checkedAt;

    @Column(nullable = false)
    private Integer responseMs;
}
