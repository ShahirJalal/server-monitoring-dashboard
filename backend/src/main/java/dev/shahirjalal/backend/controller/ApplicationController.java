package dev.shahirjalal.backend.controller;

import dev.shahirjalal.backend.dto.ApplicationRequest;
import dev.shahirjalal.backend.dto.PublicApplicationView;
import dev.shahirjalal.backend.dto.ResponseTimes;
import dev.shahirjalal.backend.dto.UptimeSummary;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.exception.NotFoundException;
import dev.shahirjalal.backend.service.ApplicationService;
import dev.shahirjalal.backend.service.FaviconService;
import dev.shahirjalal.backend.service.HealthCheckService;
import dev.shahirjalal.backend.service.ResponseTimeService;
import dev.shahirjalal.backend.service.UptimeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * GETs are public, but visitors who aren't logged in only see applications marked
 * public -- and only the events, uptime and response times that belong to those.
 * Hidden apps answer 404 rather than 403 so their existence doesn't leak.
 */
@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {

    static final int MAX_EVENT_HOURS = 24 * 7;
    static final int MAX_EVENTS = 500;

    private final ApplicationService applicationService;
    private final UptimeService uptimeService;
    private final HealthCheckService healthCheckService;
    private final ResponseTimeService responseTimeService;
    private final FaviconService faviconService;

    /** Admins get the full rows (the edit form needs them); visitors get {@link PublicApplicationView}. */
    @GetMapping
    public List<?> getAllApplications(Authentication auth) {
        List<ApplicationEntity> applications = visibleApplications(auth);
        return isAdmin(auth) ? applications : applications.stream().map(PublicApplicationView::of).toList();
    }

    /** 7-day uptime and a 24h status strip for every visible application. */
    @GetMapping("/uptime")
    public List<UptimeSummary> getUptime(Authentication auth) {
        return uptimeService.summarize(visibleApplications(auth));
    }

    /** Status changes in the last {@code hours} hours (max a week), newest first. */
    @GetMapping("/events")
    public List<StatusEvent> getRecentEvents(
            @RequestParam(defaultValue = "24") int hours,
            @RequestParam(defaultValue = "50") int limit,
            Authentication auth) {

        if (hours < 1 || hours > MAX_EVENT_HOURS || limit < 1 || limit > MAX_EVENTS) {
            throw new IllegalArgumentException(
                    "hours must be 1-" + MAX_EVENT_HOURS + " and limit 1-" + MAX_EVENTS);
        }
        List<StatusEvent> events = applicationService.getRecentEvents(Duration.ofHours(hours), limit);
        if (isAdmin(auth)) {
            return events;
        }
        Set<Long> visible = visibleIds(auth);
        return events.stream().filter(event -> visible.contains(event.getApplicationId())).toList();
    }

    /** p50/p95 response times for the chart: range is 1h, 24h or 7d. */
    @GetMapping("/response-times")
    public ResponseTimes getResponseTimes(@RequestParam(defaultValue = "24h") String range, Authentication auth) {
        return responseTimeService.get(ResponseTimeService.Range.parse(range), visibleIds(auth));
    }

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

    @GetMapping("/{id}")
    public Object getApplication(@PathVariable Long id, Authentication auth) {
        ApplicationEntity application = requireVisible(id, auth);
        return isAdmin(auth) ? application : PublicApplicationView.of(application);
    }

    /**
     * The site's favicon, fetched and cached by the server. The bytes come from
     * another site, so they're served with a sandboxing CSP: an SVG opened directly
     * can't run script on this origin. "private" keeps shared caches (Cloudflare)
     * from handing a private app's icon to a visitor.
     */
    @GetMapping("/{id}/favicon")
    public ResponseEntity<byte[]> getFavicon(@PathVariable Long id, Authentication auth) {
        ApplicationEntity application = requireVisible(id, auth);
        return faviconService.get(application.getUrl())
                .map(icon -> ResponseEntity.ok()
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .contentType(MediaType.parseMediaType(icon.contentType()))
                        .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                        .header("X-Content-Type-Options", "nosniff")
                        .body(icon.data()))
                .orElseGet(() -> ResponseEntity.notFound()
                        .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
                        .build());
    }

    @GetMapping("/{id}/history")
    public List<StatusEvent> getHistory(@PathVariable Long id, Authentication auth) {
        requireVisible(id, auth);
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

    private ApplicationEntity requireVisible(Long id, Authentication auth) {
        ApplicationEntity application = applicationService.findById(id);
        if (!isAdmin(auth) && !application.shownPublicly()) {
            throw new NotFoundException("Application not found: " + id);
        }
        return application;
    }

    private List<ApplicationEntity> visibleApplications(Authentication auth) {
        List<ApplicationEntity> all = applicationService.findAll();
        return isAdmin(auth) ? all : all.stream().filter(ApplicationEntity::shownPublicly).toList();
    }

    private Set<Long> visibleIds(Authentication auth) {
        return visibleApplications(auth).stream().map(ApplicationEntity::getId).collect(Collectors.toSet());
    }

    static boolean isAdmin(Authentication auth) {
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    }
}
