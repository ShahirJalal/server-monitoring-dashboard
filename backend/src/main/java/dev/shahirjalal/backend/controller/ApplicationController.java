package dev.shahirjalal.backend.controller;

import dev.shahirjalal.backend.dto.ApplicationRequest;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.dto.UptimeSummary;
import dev.shahirjalal.backend.service.ApplicationService;
import dev.shahirjalal.backend.service.HealthCheckService;
import dev.shahirjalal.backend.service.UptimeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;
    private final UptimeService uptimeService;
    private final HealthCheckService healthCheckService;

    @GetMapping
    public List<ApplicationEntity> getAllApplications() {
        return applicationService.findAll();
    }

    /** 7-day uptime and a 24h status strip for every application. Public, like the list. */
    @GetMapping("/uptime")
    public List<UptimeSummary> getUptime() {
        return uptimeService.summarizeAll();
    }

    /** Latest status changes across all applications. */
    @GetMapping("/events")
    public List<StatusEvent> getRecentEvents() {
        return applicationService.getRecentEvents();
    }

    /** Runs a health check right away instead of waiting for the next scheduled one. */
    @PostMapping("/{id}/check")
    public ApplicationEntity checkNow(@PathVariable Long id) {
        return healthCheckService.checkNow(id);
    }

    @GetMapping("/{id}")
    public ApplicationEntity getApplication(@PathVariable Long id) {
        return applicationService.findById(id);
    }

    @GetMapping("/{id}/history")
    public List<StatusEvent> getHistory(@PathVariable Long id) {
        return applicationService.getHistory(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationEntity createApplication(@Valid @RequestBody ApplicationRequest request) {
        return applicationService.save(request);
    }

    @PutMapping("/{id}")
    public ApplicationEntity updateApplication(
            @PathVariable Long id,
            @Valid @RequestBody ApplicationRequest request) {

        return applicationService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteApplication(@PathVariable Long id) {
        applicationService.delete(id);
    }
}
