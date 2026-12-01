package dev.shahirjalal.backend.dto;

import dev.shahirjalal.backend.enums.Status;

import java.util.List;

/**
 * @param applicationId    the application this summary is for
 * @param uptimePercent7d  share of the last 7 days the app was reachable (RUNNING or
 *                         DEGRADED), out of the time its status was known; null if
 *                         there is no history yet
 * @param last24h          48 half-hour buckets, oldest first; each holds the worst status
 *                         seen in that half hour, or null where there is no data
 */
public record UptimeSummary(Long applicationId, Double uptimePercent7d, List<Status> last24h) {
}
