package dev.shahirjalal.backend.controller;

import dev.shahirjalal.backend.dto.DockerContainerInfo;
import dev.shahirjalal.backend.dto.DockerUsage;
import dev.shahirjalal.backend.dto.HostMetricsResponse;
import dev.shahirjalal.backend.dto.ServerCheck;
import dev.shahirjalal.backend.service.AlertService;
import dev.shahirjalal.backend.service.DockerClientService;
import dev.shahirjalal.backend.service.HostMetricsService;
import dev.shahirjalal.backend.service.ServerChecksService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Host-level info: not covered by the applications' public GET rule, so these stay
 * behind login (SecurityConfig's default-deny) -- CPU/memory/disk/uptime and a list
 * of every container on the host are more sensitive than "is app X reachable".
 */
@Profile("!public")
@RestController
@RequestMapping("/api/system")
@RequiredArgsConstructor
public class SystemController {

    private final HostMetricsService hostMetricsService;
    private final DockerClientService dockerClientService;
    private final ServerChecksService serverChecksService;
    private final AlertService alertService;

    public record AlertStatus(boolean enabled) {
    }

    @GetMapping("/metrics")
    public HostMetricsResponse metrics() {
        return hostMetricsService.getCurrent();
    }

    @GetMapping("/containers")
    public List<DockerContainerInfo> containers() {
        return dockerClientService.listContainers();
    }

    @GetMapping("/docker-usage")
    public DockerUsage dockerUsage() {
        return dockerClientService.getUsage();
    }

    @GetMapping("/checks")
    public List<ServerCheck> checks() {
        return serverChecksService.runAll();
    }

    @GetMapping("/alerts")
    public AlertStatus alertStatus() {
        return new AlertStatus(alertService.isEnabled());
    }

    @PostMapping("/alerts/test")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void sendTestAlert() {
        if (!alertService.isEnabled()) {
            throw new IllegalArgumentException("Notifications are off: set NTFY_TOPIC and redeploy.");
        }
        alertService.send("Test alert from the Server Monitoring Dashboard. Notifications are working.");
    }
}
