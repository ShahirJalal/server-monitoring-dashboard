package dev.shahirjalal.backend.repository;

import dev.shahirjalal.backend.entity.ResponseSample;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:samples;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ResponseSampleRepositoryTest {

    @Autowired
    private ResponseSampleRepository repository;

    @Test
    void findPointsSince_andDeleteOlderThan() {

        Instant now = Instant.parse("2026-12-01T12:00:00Z");
        repository.save(ResponseSample.builder().applicationId(1L).checkedAt(now.minusSeconds(60)).responseMs(12).build());
        repository.save(ResponseSample.builder().applicationId(1L).checkedAt(now.minusSeconds(7200)).responseMs(40).build());

        assertThat(repository.findPointsSince(now.minusSeconds(3600)))
                .containsExactly(new ResponseSampleRepository.Point(1L, now.minusSeconds(60), 12));

        assertThat(repository.deleteOlderThan(now.minusSeconds(3600))).isEqualTo(1);
        assertThat(repository.count()).isEqualTo(1);
    }
}
