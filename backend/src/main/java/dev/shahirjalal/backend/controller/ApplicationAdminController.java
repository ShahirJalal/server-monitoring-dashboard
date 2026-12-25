package dev.shahirjalal.backend.controller;

import dev.shahirjalal.backend.dto.ApplicationRequest;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.service.ApplicationService;
import dev.shahirjalal.backend.service.HealthCheckService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Everything that changes applications or triggers checks. All of it needs a login
 * (SecurityConfig's default-deny), and it's kept apart from the read-only
 * {@link ApplicationController} so the public deployment can leave it out entirely.
 */
@Profile("!public")
@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationAdminController {

    private final ApplicationService applicationService;
    private final HealthCheckService healthCheckService;

    /** Runs every check right away (the "Check all now" button). */
    @PostMapping("/check-all")
    public List<ApplicationEntity> checkAll() {
        healthCheckService.checkAll();
        return applicationService.findAll();
    }

    /** Runs a health check right away instead of waiting for the next scheduled one. */
    @PostMapping("/{id}/check")
    public ApplicationEntity checkNow(@PathVariable Long id) {
        return healthCheckService.checkNow(id);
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
