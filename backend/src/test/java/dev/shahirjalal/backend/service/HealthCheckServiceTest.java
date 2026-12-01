package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.repository.ApplicationRepository;
import dev.shahirjalal.backend.repository.StatusEventRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HealthCheckServiceTest {

    @Mock
    private ApplicationRepository repository;

    @Mock
    private StatusEventRepository statusEventRepository;

    @Mock
    private AlertService alertService;

    @Mock
    private HealthProbe probe;

    @Mock
    private ResponseTimeService responseTimeService;

    private HealthCheckService service;

    @BeforeEach
    void setUp() {
        service = new HealthCheckService(repository, statusEventRepository, alertService, probe, responseTimeService, "host.docker.internal");
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    private ApplicationEntity tracked(Status status) {
        ApplicationEntity app = ApplicationEntity.builder().id(1L).name("api").port(8080).status(status).build();
        when(repository.findAll()).thenReturn(List.of(app));
        when(repository.findById(1L)).thenReturn(Optional.of(app));
        return app;
    }

    @Test
    void probesTheConfiguredHost_notLocalhost() {

        tracked(Status.RUNNING);
        when(probe.probe(eq("host.docker.internal"), any())).thenReturn(new ProbeResult(Status.RUNNING, 3, "ok"));

        service.checkAll();

        verify(probe).probe(eq("host.docker.internal"), any());
    }

    @Test
    void firstCheck_fromUnknown_recordsHistoryButDoesNotAlert() {

        ApplicationEntity app = tracked(Status.UNKNOWN);
        when(probe.probe(any(), any())).thenReturn(new ProbeResult(Status.RUNNING, 12, "Port open in 12ms"));

        service.checkAll();

        assertThat(app.getStatus()).isEqualTo(Status.RUNNING);
        assertThat(app.getLastCheckedAt()).isNotNull();
        assertThat(app.getLastResponseMs()).isEqualTo(12);
        verify(statusEventRepository).save(any(StatusEvent.class));
        verify(alertService, never()).send(any());
    }

    @Test
    void statusFlips_afterKnownState_recordsDetailAndAlerts() {

        ApplicationEntity app = tracked(Status.RUNNING);
        when(probe.probe(any(), any())).thenReturn(new ProbeResult(Status.DEGRADED, 2410, "HTTP 503 in 2410ms"));

        service.checkAll();

        assertThat(app.getStatus()).isEqualTo(Status.DEGRADED);
        ArgumentCaptor<StatusEvent> event = ArgumentCaptor.forClass(StatusEvent.class);
        verify(statusEventRepository).save(event.capture());
        assertThat(event.getValue().getDetail()).isEqualTo("HTTP 503 in 2410ms");
        verify(alertService).send(contains("api is now DEGRADED"));
    }

    @Test
    void noChange_doesNotRecordOrAlert() {

        tracked(Status.RUNNING);
        when(probe.probe(any(), any())).thenReturn(new ProbeResult(Status.RUNNING, 5, "ok"));

        service.checkAll();

        verify(statusEventRepository, never()).save(any());
        verify(alertService, never()).send(any());
    }

    @Test
    void appDeletedDuringCheck_isNotRecreated() {

        ApplicationEntity app = ApplicationEntity.builder().id(1L).name("api").port(8080).status(Status.RUNNING).build();
        when(repository.findAll()).thenReturn(List.of(app));
        when(repository.findById(1L)).thenReturn(Optional.empty());
        when(probe.probe(any(), any())).thenReturn(new ProbeResult(Status.STOPPED, null, "down"));

        service.checkAll();

        verify(repository, never()).save(any());
        verify(statusEventRepository, never()).save(any());
    }

    @Test
    void checkNow_appliesResultAndSaves() {

        ApplicationEntity app = ApplicationEntity.builder().id(1L).name("api").port(8080).status(Status.RUNNING).build();
        when(repository.findById(1L)).thenReturn(Optional.of(app));
        when(probe.probe(any(), any())).thenReturn(new ProbeResult(Status.STOPPED, null, "Nothing listening"));
        when(repository.save(app)).thenReturn(app);

        ApplicationEntity result = service.checkNow(1L);

        assertThat(result.getStatus()).isEqualTo(Status.STOPPED);
        assertThat(result.getLastResponseMs()).isNull();
        verify(alertService).send(contains("STOPPED"));
    }
}
