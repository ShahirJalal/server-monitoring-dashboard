package dev.shahirjalal.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Hibernate adds a CHECK constraint listing the allowed values for each enum column
 * when it first creates a table, but ddl-auto=update never updates those constraints
 * afterwards. Adding an enum value (DEGRADED, UNKNOWN) then makes every insert that
 * uses it fail. The Java enums already validate these columns, so the constraints
 * add nothing -- drop them on startup. A no-op once they're gone.
 */
@Slf4j
@Component
@Profile("!public")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EnumConstraintCleanup implements ApplicationRunner {

    /** table, constraint -- Postgres' default names for Hibernate's enum checks. */
    static final List<String[]> STALE_CONSTRAINTS = List.of(
            new String[]{"applications", "applications_status_check"},
            new String[]{"applications", "applications_check_type_check"},
            new String[]{"status_events", "status_events_old_status_check"},
            new String[]{"status_events", "status_events_new_status_check"});

    private final JdbcTemplate jdbcTemplate;

    public EnumConstraintCleanup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String[] entry : STALE_CONSTRAINTS) {
            try {
                jdbcTemplate.execute("ALTER TABLE " + entry[0] + " DROP CONSTRAINT IF EXISTS " + entry[1]);
            } catch (RuntimeException ex) {
                log.warn("Could not drop constraint {} on {}: {}", entry[1], entry[0], ex.getMessage());
            }
        }
    }
}
