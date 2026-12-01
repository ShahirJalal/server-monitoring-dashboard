package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.dto.UptimeSummary;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.enums.Status;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UptimeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    private static StatusEvent event(Duration ago, Status from, Status to) {
        return StatusEvent.builder()
                .applicationId(1L).applicationName("api")
                .oldStatus(from).newStatus(to)
                .occurredAt(NOW.minus(ago))
                .build();
    }

    @Test
    void noHistory_givesNullUptimeAndEmptyStrip() {

        UptimeSummary summary = UptimeService.summarize(1L, null, List.of(), NOW);

        assertThat(summary.uptimePercent7d()).isNull();
        assertThat(summary.last24h()).hasSize(48).containsOnlyNulls();
    }

    @Test
    void runningTheWholeWindow_is100Percent() {

        UptimeSummary summary = UptimeService.summarize(1L, Status.RUNNING, List.of(), NOW);

        assertThat(summary.uptimePercent7d()).isEqualTo(100.0);
        assertThat(summary.last24h()).containsOnly(Status.RUNNING);
    }

    @Test
    void outageIsCountedAndMarkedInTheRightBucket() {

        // Down for 6 of the window's 168 hours: 162/168 = 96.4% up. The outage ended
        // exactly 24h ago, so none of it shows in the 24h strip.
        UptimeSummary before = UptimeService.summarize(1L, Status.RUNNING, List.of(
                event(Duration.ofHours(30), Status.RUNNING, Status.STOPPED),
                event(Duration.ofHours(24), Status.STOPPED, Status.RUNNING)), NOW);

        assertThat(before.uptimePercent7d()).isEqualTo(96.4);
        assertThat(before.last24h()).containsOnly(Status.RUNNING);

        // A 10-minute outage starting 50 minutes ago lands in the second-to-last bucket.
        UptimeSummary recent = UptimeService.summarize(1L, Status.RUNNING, List.of(
                event(Duration.ofMinutes(50), Status.RUNNING, Status.STOPPED),
                event(Duration.ofMinutes(40), Status.STOPPED, Status.RUNNING)), NOW);

        assertThat(recent.last24h().get(46)).isEqualTo(Status.STOPPED);
        assertThat(recent.last24h().get(47)).isEqualTo(Status.RUNNING);
        assertThat(recent.last24h().get(45)).isEqualTo(Status.RUNNING);
    }

    @Test
    void degradedCountsAsUp_butShowsInTheStrip() {

        UptimeSummary summary = UptimeService.summarize(1L, Status.RUNNING, List.of(
                event(Duration.ofMinutes(20), Status.RUNNING, Status.DEGRADED)), NOW);

        assertThat(summary.uptimePercent7d()).isEqualTo(100.0);
        assertThat(summary.last24h().get(47)).isEqualTo(Status.DEGRADED);
    }

    @Test
    void appDiscoveredRecently_onlyCountsKnownTime() {

        // Discovered 2 hours ago, down for the last hour: 50% of the known time.
        UptimeSummary summary = UptimeService.summarize(1L, null, List.of(
                event(Duration.ofHours(2), Status.UNKNOWN, Status.RUNNING),
                event(Duration.ofHours(1), Status.RUNNING, Status.STOPPED)), NOW);

        assertThat(summary.uptimePercent7d()).isEqualTo(50.0);
        assertThat(summary.last24h().subList(0, 44)).containsOnlyNulls();
        assertThat(summary.last24h().get(44)).isEqualTo(Status.RUNNING);
        assertThat(summary.last24h().get(47)).isEqualTo(Status.STOPPED);
    }
}
