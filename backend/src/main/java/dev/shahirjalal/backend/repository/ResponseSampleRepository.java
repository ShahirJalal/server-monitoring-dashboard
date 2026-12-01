package dev.shahirjalal.backend.repository;

import dev.shahirjalal.backend.entity.ResponseSample;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
public interface ResponseSampleRepository extends JpaRepository<ResponseSample, Long> {

    /** Only the columns the chart needs, as plain records, so a week of samples stays cheap to load. */
    record Point(Long applicationId, Instant checkedAt, Integer responseMs) {
    }

    @Query("select new dev.shahirjalal.backend.repository.ResponseSampleRepository$Point("
            + "s.applicationId, s.checkedAt, s.responseMs) from ResponseSample s where s.checkedAt > :since")
    List<Point> findPointsSince(Instant since);

    @Modifying
    @Transactional
    @Query("delete from ResponseSample s where s.checkedAt < :before")
    int deleteOlderThan(Instant before);
}
