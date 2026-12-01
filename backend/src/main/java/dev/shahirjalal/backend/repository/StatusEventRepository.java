package dev.shahirjalal.backend.repository;

import dev.shahirjalal.backend.entity.StatusEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface StatusEventRepository extends JpaRepository<StatusEvent, Long> {

    List<StatusEvent> findTop20ByApplicationIdOrderByOccurredAtDesc(Long applicationId);

    List<StatusEvent> findByOccurredAtAfterOrderByOccurredAtDesc(Instant since, Pageable page);

    /** Every event since {@code since}, oldest first -- the input for uptime calculations. */
    List<StatusEvent> findByOccurredAtAfterOrderByOccurredAtAsc(Instant since);

    /** The latest event at or before {@code at}: what each app's status was when a window opened. */
    Optional<StatusEvent> findFirstByApplicationIdAndOccurredAtLessThanEqualOrderByOccurredAtDesc(
            Long applicationId, Instant at);
}
