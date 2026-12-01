package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.dto.UptimeSummary;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.repository.ApplicationRepository;
import dev.shahirjalal.backend.repository.StatusEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Turns the status_events log into uptime numbers. Between two events an app is
 * assumed to stay in the state the earlier event moved it to.
 */
@Service
@RequiredArgsConstructor
public class UptimeService {

    static final Duration UPTIME_WINDOW = Duration.ofDays(7);
    static final Duration STRIP_WINDOW = Duration.ofHours(24);
    static final int STRIP_BUCKETS = 48;

    private final ApplicationRepository applicationRepository;
    private final StatusEventRepository statusEventRepository;

    public List<UptimeSummary> summarizeAll() {

        Instant now = Instant.now();
        Instant windowStart = now.minus(UPTIME_WINDOW);

        Map<Long, List<StatusEvent>> eventsByApp = statusEventRepository
                .findByOccurredAtAfterOrderByOccurredAtAsc(windowStart).stream()
                .collect(Collectors.groupingBy(StatusEvent::getApplicationId));

        List<UptimeSummary> summaries = new ArrayList<>();
        for (ApplicationEntity app : applicationRepository.findAll()) {
            Status initial = statusEventRepository
                    .findFirstByApplicationIdAndOccurredAtLessThanEqualOrderByOccurredAtDesc(app.getId(), windowStart)
                    .map(StatusEvent::getNewStatus)
                    .orElse(null);
            summaries.add(summarize(app.getId(), initial, eventsByApp.getOrDefault(app.getId(), List.of()), now));
        }
        return summaries;
    }

    /**
     * @param initial status at the start of the 7-day window (null if unknown)
     * @param events  this app's events inside the window, oldest first
     */
    static UptimeSummary summarize(Long applicationId, Status initial, List<StatusEvent> events, Instant now) {

        Instant windowStart = now.minus(UPTIME_WINDOW);
        Instant stripStart = now.minus(STRIP_WINDOW);
        long bucketMs = STRIP_WINDOW.toMillis() / STRIP_BUCKETS;

        long knownMs = 0;
        long upMs = 0;
        Status[] buckets = new Status[STRIP_BUCKETS];

        Instant cursor = windowStart;
        Status current = initial;

        for (int i = 0; i <= events.size(); i++) {

            Instant segmentEnd = i < events.size() ? events.get(i).getOccurredAt() : now;

            if (isKnown(current) && segmentEnd.isAfter(cursor)) {
                long length = Duration.between(cursor, segmentEnd).toMillis();
                knownMs += length;
                if (current != Status.STOPPED) {
                    upMs += length;
                }
                markBuckets(buckets, current, cursor, segmentEnd, stripStart, bucketMs);
            }

            if (i < events.size()) {
                cursor = segmentEnd;
                current = events.get(i).getNewStatus();
            }
        }

        Double uptime = knownMs == 0 ? null : Math.round(upMs * 1000.0 / knownMs) / 10.0;
        return new UptimeSummary(applicationId, uptime, Arrays.asList(buckets));
    }

    private static void markBuckets(
            Status[] buckets, Status status, Instant from, Instant to, Instant stripStart, long bucketMs) {

        long startMs = Math.max(0, Duration.between(stripStart, from).toMillis());
        long endMs = Duration.between(stripStart, to).toMillis();
        if (endMs <= 0) {
            return;
        }

        int first = (int) (startMs / bucketMs);
        int last = (int) Math.min(STRIP_BUCKETS - 1, (endMs - 1) / bucketMs);
        for (int b = first; b <= last; b++) {
            if (severity(status) > severity(buckets[b])) {
                buckets[b] = status;
            }
        }
    }

    private static boolean isKnown(Status status) {
        return status != null && status != Status.UNKNOWN;
    }

    private static int severity(Status status) {
        if (status == null) return 0;
        return switch (status) {
            case RUNNING -> 1;
            case DEGRADED -> 2;
            case STOPPED -> 3;
            case UNKNOWN -> 0;
        };
    }
}
