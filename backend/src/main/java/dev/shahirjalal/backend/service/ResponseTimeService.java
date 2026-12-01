package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.dto.ResponseTimes;
import dev.shahirjalal.backend.entity.ResponseSample;
import dev.shahirjalal.backend.repository.ResponseSampleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Records response times from health checks and turns them into percentile buckets. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResponseTimeService {

    static final Duration RETENTION = Duration.ofDays(7);

    /** Checks run every 30s; one sample a minute per app is plenty for the charts. */
    static final Duration SAMPLE_EVERY = Duration.ofSeconds(55);

    /** Charts are polled by every open dashboard; the numbers barely move within a minute. */
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    public enum Range {
        HOUR("1h", Duration.ofHours(1), 60),
        DAY("24h", Duration.ofHours(24), 48),
        WEEK("7d", Duration.ofDays(7), 84);

        final String label;
        final Duration window;
        final int buckets;

        Range(String label, Duration window, int buckets) {
            this.label = label;
            this.window = window;
            this.buckets = buckets;
        }

        public static Range parse(String value) {
            for (Range range : values()) {
                if (range.label.equalsIgnoreCase(value)) {
                    return range;
                }
            }
            throw new IllegalArgumentException("range must be 1h, 24h or 7d");
        }
    }

    /** Keyed by range and the set of visible apps (visitors and admins see different sets). */
    private record CacheKey(Range range, Set<Long> visibleIds) {
    }

    private record Cached(Instant at, ResponseTimes value) {
    }

    private final ResponseSampleRepository repository;
    private final Map<CacheKey, Cached> cache = new ConcurrentHashMap<>();
    private final Map<Long, Instant> lastSampleAt = new ConcurrentHashMap<>();

    public void record(Long applicationId, Integer responseMs, Instant at) {
        if (responseMs == null) {
            return;
        }
        Instant previous = lastSampleAt.get(applicationId);
        if (previous == null || !at.isBefore(previous.plus(SAMPLE_EVERY))) {
            lastSampleAt.put(applicationId, at);
            repository.save(ResponseSample.builder()
                    .applicationId(applicationId).responseMs(responseMs).checkedAt(at).build());
        }
    }

    /** @param visibleIds apps the caller may see; samples for anything else are ignored */
    public ResponseTimes get(Range range, Set<Long> visibleIds) {
        Instant now = Instant.now();
        CacheKey key = new CacheKey(range, Set.copyOf(visibleIds));
        Cached cached = cache.get(key);
        if (cached == null || cached.at().plus(CACHE_TTL).isBefore(now)) {
            cache.entrySet().removeIf(entry -> entry.getValue().at().plus(CACHE_TTL).isBefore(now));
            cached = new Cached(now, summarize(range, repository.findPointsSince(now.minus(range.window)), visibleIds, now));
            cache.put(key, cached);
        }
        return cached.value();
    }

    static ResponseTimes summarize(
            Range range, List<ResponseSampleRepository.Point> points, Set<Long> visibleIds, Instant now) {

        Instant start = now.minus(range.window);
        long bucketMs = range.window.toMillis() / range.buckets;

        List<List<Integer>> perBucket = new ArrayList<>();
        for (int i = 0; i < range.buckets; i++) {
            perBucket.add(new ArrayList<>());
        }
        Map<Long, List<Integer>> perApp = new HashMap<>();

        for (ResponseSampleRepository.Point point : points) {
            if (!visibleIds.contains(point.applicationId())) {
                continue;
            }
            long offset = Duration.between(start, point.checkedAt()).toMillis();
            if (offset < 0) {
                continue;
            }
            int index = (int) Math.min(range.buckets - 1, offset / bucketMs);
            perBucket.get(index).add(point.responseMs());
            perApp.computeIfAbsent(point.applicationId(), id -> new ArrayList<>()).add(point.responseMs());
        }

        List<ResponseTimes.Bucket> buckets = new ArrayList<>();
        for (int i = 0; i < range.buckets; i++) {
            List<Integer> values = perBucket.get(i);
            buckets.add(new ResponseTimes.Bucket(
                    start.plusMillis(i * bucketMs), percentile(values, 50), percentile(values, 95)));
        }

        List<ResponseTimes.AppPercentile> slowest = perApp.entrySet().stream()
                .map(entry -> new ResponseTimes.AppPercentile(entry.getKey(), percentile(entry.getValue(), 95)))
                .sorted(Comparator.comparingInt(ResponseTimes.AppPercentile::p95).reversed())
                .toList();

        return new ResponseTimes(range.label, bucketMs / 1000, buckets, slowest);
    }

    /** Nearest-rank percentile; null for an empty list. Sorts the list in place. */
    static Integer percentile(List<Integer> values, int percent) {
        if (values.isEmpty()) {
            return null;
        }
        Collections.sort(values);
        int rank = (int) Math.ceil(percent / 100.0 * values.size());
        return values.get(Math.max(0, rank - 1));
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public void prune() {
        int deleted = repository.deleteOlderThan(Instant.now().minus(RETENTION));
        if (deleted > 0) {
            log.debug("Pruned {} response samples older than {}", deleted, RETENTION);
        }
    }
}
