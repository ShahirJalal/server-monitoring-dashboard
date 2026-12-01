package dev.shahirjalal.backend.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Recreates the stale constraint an old production database has, then cleans it up. */
class EnumConstraintCleanupTest {

    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                "jdbc:h2:mem:constraints;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("CREATE TABLE applications (id INT, status VARCHAR(255), check_type VARCHAR(255), "
                + "CONSTRAINT applications_status_check CHECK (status IN ('RUNNING', 'STOPPED')))");
        jdbc.execute("CREATE TABLE status_events (id INT, old_status VARCHAR(255), new_status VARCHAR(255))");
    }

    @AfterEach
    void tearDown() {
        jdbc.execute("DROP ALL OBJECTS");
    }

    @Test
    void staleConstraintRejectsNewStatuses_untilCleanedUp() {

        assertThatThrownBy(() -> jdbc.update("INSERT INTO applications VALUES (1, 'UNKNOWN', 'HTTP')"))
                .hasMessageContaining("APPLICATIONS_STATUS_CHECK");

        new EnumConstraintCleanup(jdbc).run(null);

        assertThatCode(() -> jdbc.update("INSERT INTO applications VALUES (1, 'DEGRADED', 'HTTP')"))
                .doesNotThrowAnyException();
    }

    @Test
    void isSafeToRunWhenConstraintsAreAlreadyGone() {
        EnumConstraintCleanup cleanup = new EnumConstraintCleanup(jdbc);
        cleanup.run(null);
        assertThatCode(() -> cleanup.run(null)).doesNotThrowAnyException();
    }
}
