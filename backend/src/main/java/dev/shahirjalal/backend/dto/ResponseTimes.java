package dev.shahirjalal.backend.dto;

import java.time.Instant;
import java.util.List;

/**
 * Response-time chart data for one range.
 *
 * @param buckets oldest first; p50/p95 are null for a bucket with no samples
 * @param slowest per-app p95 over the whole range, slowest first
 */
public record ResponseTimes(String range, long bucketSeconds, List<Bucket> buckets, List<AppPercentile> slowest) {

    public record Bucket(Instant start, Integer p50, Integer p95) {
    }

    public record AppPercentile(Long applicationId, int p95) {
    }
}
