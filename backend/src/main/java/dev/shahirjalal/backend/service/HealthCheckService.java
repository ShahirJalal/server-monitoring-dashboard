package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.exception.NotFoundException;
import dev.shahirjalal.backend.repository.ApplicationRepository;
import dev.shahirjalal.backend.repository.StatusEventRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Periodically probes every tracked application and keeps its status in sync with
 * reality, instead of relying on whatever status was last typed in by hand.
 *
 * All tracked applications are assumed to run on the same host as this backend
 * (a single home server). Inside Docker, "localhost" is the backend container
 * itself, so in production {@code app.health-check.host} must point at the host --
 * docker-compose.yml sets it to host.docker.internal.
 *
 * Every observed transition is recorded to {@link StatusEventRepository} for history,
 * and pushed through {@link AlertService} -- except the very first check on a given
 * application (UNKNOWN -> something), which is "discovery", not "news".
 */
@Slf4j
@Service
public class HealthCheckService {

    private final ApplicationRepository repository;
    private final StatusEventRepository statusEventRepository;
    private final AlertService alertService;
    private final HealthProbe probe;
    private final ResponseTimeService responseTimeService;
    private final String healthCheckHost;

    /** Probes run in parallel so one hung HTTP check can't hold up all the others. */
    private final ExecutorService probeExecutor = Executors.newFixedThreadPool(8, runnable -> {
        Thread thread = new Thread(runnable, "health-probe");
        thread.setDaemon(true);
        return thread;
    });

    public HealthCheckService(
            ApplicationRepository repository,
            StatusEventRepository statusEventRepository,
            AlertService alertService,
            HealthProbe probe,
            ResponseTimeService responseTimeService,
            @Value("${app.health-check.host:localhost}") String healthCheckHost) {
        this.repository = repository;
        this.statusEventRepository = statusEventRepository;
        this.alertService = alertService;
        this.probe = probe;
        this.responseTimeService = responseTimeService;
        this.healthCheckHost = healthCheckHost;
    }

    @Scheduled(fixedDelayString = "${app.health-check.interval-ms:30000}")
    public void checkAll() {

        List<ApplicationEntity> applications = repository.findAll();
        if (applications.isEmpty()) {
            return;
        }

        List<CompletableFuture<ProbeResult>> results = applications.stream()
                .map(app -> CompletableFuture.supplyAsync(() -> probe.probe(healthCheckHost, app), probeExecutor))
                .toList();

        for (int i = 0; i < applications.size(); i++) {
            ProbeResult result = results.get(i).join();
            // Re-read before writing: probes can take seconds, and the app may have been
            // edited or deleted meanwhile -- saving the stale copy would undo that.
            repository.findById(applications.get(i).getId()).ifPresent(fresh -> {
                synchronized (this) {
                    apply(fresh, result);
                    repository.save(fresh);
                }
            });
        }
    }

    /** Runs a check immediately for one application (the "Check now" button). */
    public ApplicationEntity checkNow(Long id) {

        ApplicationEntity application = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Application not found: " + id));
        ProbeResult result = probe.probe(healthCheckHost, application);

        synchronized (this) {
            ApplicationEntity fresh = repository.findById(id)
                    .orElseThrow(() -> new NotFoundException("Application not found: " + id));
            apply(fresh, result);
            return repository.save(fresh);
        }
    }

    private void apply(ApplicationEntity application, ProbeResult result) {

        Instant now = Instant.now();
        Status previous = application.getStatus();
        Status observed = result.status();

        if (previous != observed) {

            application.setStatus(observed);
            application.setLastStatusChangeAt(now);
            log.info("Application '{}' (port {}) changed status to {}: {}",
                    application.getName(), application.getPort(), observed, result.detail());

            statusEventRepository.save(StatusEvent.builder()
                    .applicationId(application.getId())
                    .applicationName(application.getName())
                    .oldStatus(previous)
                    .newStatus(observed)
                    .occurredAt(now)
                    .detail(result.detail())
                    .build());

            if (previous != Status.UNKNOWN) {
                alertService.send(String.format(
                        "%s is now %s (was %s): %s", application.getName(), observed, previous, result.detail()));
            }
        }

        application.setLastResponseMs(result.responseMs());
        application.setLastCheckedAt(now);
        responseTimeService.record(application.getId(), result.responseMs(), now);
    }

    @PreDestroy
    void shutdown() {
        probeExecutor.shutdownNow();
    }
}
