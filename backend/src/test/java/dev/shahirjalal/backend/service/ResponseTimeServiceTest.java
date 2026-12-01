package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.dto.ResponseTimes;
import dev.shahirjalal.backend.repository.ResponseSampleRepository;
import dev.shahirjalal.backend.repository.ResponseSampleRepository.Point;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResponseTimeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @Test
    void percentile_usesNearestRank() {
        assertThat(ResponseTimeService.percentile(new ArrayList<>(List.of(5, 1, 3, 2, 4)), 50)).isEqualTo(3);
        assertThat(ResponseTimeService.percentile(new ArrayList<>(List.of(10, 20, 30, 40, 1000)), 95)).isEqualTo(1000);
        assertThat(ResponseTimeService.percentile(new ArrayList<>(), 50)).isNull();
    }

    @Test
    void summarize_bucketsSamples_andIgnoresHiddenApps() {

        List<Point> points = List.of(
                new Point(1L, NOW.minusSeconds(3590), 10),   // first minute
                new Point(1L, NOW.minusSeconds(3580), 30),
                new Point(1L, NOW.minusSeconds(10), 200),    // last minute
                new Point(2L, NOW.minusSeconds(10), 9999));  // hidden app

        ResponseTimes result = ResponseTimeService.summarize(ResponseTimeService.Range.HOUR, points, Set.of(1L), NOW);

        assertThat(result.buckets()).hasSize(60);
        assertThat(result.bucketSeconds()).isEqualTo(60);
        assertThat(result.buckets().get(0).p50()).isEqualTo(10);
        assertThat(result.buckets().get(0).p95()).isEqualTo(30);
        assertThat(result.buckets().get(59).p95()).isEqualTo(200);
        assertThat(result.buckets().get(30).p50()).isNull();
        assertThat(result.slowest()).extracting(ResponseTimes.AppPercentile::applicationId).containsExactly(1L);
    }

    @Test
    void record_keepsAtMostOneSampleAMinute_andSkipsNoResponse() {

        ResponseSampleRepository repository = mock(ResponseSampleRepository.class);
        ResponseTimeService service = new ResponseTimeService(repository);

        service.record(1L, 20, NOW);
        service.record(1L, 25, NOW.plusSeconds(30));
        service.record(1L, null, NOW.plusSeconds(60));
        service.record(1L, 30, NOW.plusSeconds(61));

        verify(repository, times(2)).save(any());
    }

    @Test
    void parse_rejectsUnknownRange() {
        assertThat(ResponseTimeService.Range.parse("7D")).isEqualTo(ResponseTimeService.Range.WEEK);
        assertThatThrownBy(() -> ResponseTimeService.Range.parse("1y")).isInstanceOf(IllegalArgumentException.class);
    }
}
