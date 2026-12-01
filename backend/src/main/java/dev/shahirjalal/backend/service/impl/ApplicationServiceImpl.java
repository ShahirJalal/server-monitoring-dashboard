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
import org.springframework.stereotype.Service;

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
                .port(request.getPort())
                .checkType(request.getCheckType() != null ? request.getCheckType() : CheckType.TCP)
                .healthPath(normalizePath(request.getHealthPath()))
                .status(request.getStatus() != null ? request.getStatus() : Status.UNKNOWN)
                .build();

        return repository.save(application);
    }

    @Override
    public ApplicationEntity update(Long id, ApplicationRequest request) {

        ApplicationEntity existing = findById(id);

        CheckType checkType = request.getCheckType() != null ? request.getCheckType() : existing.effectiveCheckType();
        String healthPath = normalizePath(request.getHealthPath());
        boolean targetChanged = !Objects.equals(existing.getPort(), request.getPort())
                || existing.effectiveCheckType() != checkType
                || !Objects.equals(existing.getHealthPath(), healthPath);

        existing.setName(request.getName());
        existing.setDescription(request.getDescription());
        existing.setPort(request.getPort());
        existing.setCheckType(checkType);
        existing.setHealthPath(healthPath);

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
    public List<StatusEvent> getRecentEvents() {
        return statusEventRepository.findTop20ByOrderByOccurredAtDesc();
    }

    private static String normalizePath(String path) {
        return path == null || path.isBlank() ? null : path.trim();
    }

    @Override
    public List<StatusEvent> getHistory(Long id) {
        return statusEventRepository.findTop20ByApplicationIdOrderByOccurredAtDesc(id);
    }
}
