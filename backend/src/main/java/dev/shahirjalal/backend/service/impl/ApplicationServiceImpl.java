package dev.shahirjalal.backend.service.impl;

import dev.shahirjalal.backend.dto.ApplicationRequest;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.enums.CheckType;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.exception.NotFoundException;
import dev.shahirjalal.backend.repository.ApplicationRepository;
import dev.shahirjalal.backend.repository.StatusEventRepository;
import dev.shahirjalal.backend.service.ApplicationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ApplicationServiceImpl implements ApplicationService {

    private final ApplicationRepository repository;
    private final StatusEventRepository statusEventRepository;

    @Override
    public List<ApplicationEntity> findAll() {
        return repository.findAll();
    }

    @Override
    public ApplicationEntity findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Application not found: " + id));
    }

    @Override
    public ApplicationEntity save(ApplicationRequest request) {

        ApplicationEntity application = ApplicationEntity.builder()
                .name(request.getName())
                .description(request.getDescription())
                .url(blankToNull(request.getUrl()))
                .publicVisible(Boolean.TRUE.equals(request.getPublicVisible()))
                .port(request.getPort())
                .checkType(request.getCheckType() != null ? request.getCheckType() : CheckType.TCP)
                .healthPath(normalizePath(request.getHealthPath()))
                .healthyStatusCodes(normalizeCodes(request.getHealthyStatusCodes()))
                .status(request.getStatus() != null ? request.getStatus() : Status.UNKNOWN)
                .build();

        return repository.save(application);
    }

    @Override
    public ApplicationEntity update(Long id, ApplicationRequest request) {

        ApplicationEntity existing = findById(id);

        CheckType checkType = request.getCheckType() != null ? request.getCheckType() : existing.effectiveCheckType();
        String healthPath = normalizePath(request.getHealthPath());
        String healthyStatusCodes = normalizeCodes(request.getHealthyStatusCodes());
        boolean targetChanged = !Objects.equals(existing.getPort(), request.getPort())
                || existing.effectiveCheckType() != checkType
                || !Objects.equals(existing.getHealthPath(), healthPath)
                || !Objects.equals(existing.getHealthyStatusCodes(), healthyStatusCodes);

        existing.setName(request.getName());
        existing.setDescription(request.getDescription());
        existing.setUrl(blankToNull(request.getUrl()));
        if (request.getPublicVisible() != null) {
            existing.setPublicVisible(request.getPublicVisible());
        }
        existing.setPort(request.getPort());
        existing.setCheckType(checkType);
        existing.setHealthPath(healthPath);
        existing.setHealthyStatusCodes(healthyStatusCodes);

        if (targetChanged) {
            // The old status described a different target. Start over as UNKNOWN so the
            // next check counts as discovery, not as a status change worth alerting on.
            existing.setStatus(Status.UNKNOWN);
            existing.setLastResponseMs(null);
        }

        if (request.getStatus() != null) {
            existing.setStatus(request.getStatus());
        }

        return repository.save(existing);
    }

    @Override
    public void delete(Long id) {

        if (!repository.existsById(id)) {
            throw new NotFoundException("Application not found: " + id);
        }

        repository.deleteById(id);
    }

    @Override
    public List<StatusEvent> getRecentEvents(Duration window, int limit) {
        return statusEventRepository.findByOccurredAtAfterOrderByOccurredAtDesc(
                Instant.now().minus(window), PageRequest.of(0, limit));
    }

    /** " 401, 403 " -> "401,403"; blank -> null. */
    private static String normalizeCodes(String codes) {
        return codes == null || codes.isBlank() ? null : codes.replaceAll("\\s+", "");
    }

    private static String normalizePath(String path) {
        return blankToNull(path);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Override
    public List<StatusEvent> getHistory(Long id) {
        return statusEventRepository.findTop20ByApplicationIdOrderByOccurredAtDesc(id);
    }
}
