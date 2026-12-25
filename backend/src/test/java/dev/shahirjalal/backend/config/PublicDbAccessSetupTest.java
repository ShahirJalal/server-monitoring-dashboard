package dev.shahirjalal.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/** The SQL itself is checked against a real Postgres when deploying; these cover the guards around it. */
class PublicDbAccessSetupTest {

    private static final String GOOD_PASSWORD = "a1b2c3d4e5f6g7h8i9j0-_xyz";

    @Test
    void blankPassword_skipsWithoutTouchingTheDatabase() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new PublicDbAccessSetup(jdbc, mock(PlatformTransactionManager.class), "").run(null);
        verifyNoInteractions(jdbc);
    }

    @Test
    void unsafePassword_isRefusedWithoutTouchingTheDatabase() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new PublicDbAccessSetup(jdbc, mock(PlatformTransactionManager.class), "short").run(null);
        new PublicDbAccessSetup(jdbc, mock(PlatformTransactionManager.class), "x'; DROP TABLE applications; --aaaa").run(null);
        verifyNoInteractions(jdbc);
    }

    @Test
    void passwordRules() {
        assertThat(PublicDbAccessSetup.isSafePassword(GOOD_PASSWORD)).isTrue();
        assertThat(PublicDbAccessSetup.isSafePassword("too-short")).isFalse();
        assertThat(PublicDbAccessSetup.isSafePassword("has a space in it 123456")).isFalse();
        assertThat(PublicDbAccessSetup.isSafePassword("quote'quote'quote'quote")).isFalse();
        assertThat(PublicDbAccessSetup.isSafePassword(null)).isFalse();
    }

    @Test
    void roleIsReadOnly_andEveryTableGetsASelectOnlyPolicy() {

        List<String> sql = PublicDbAccessSetup.statements(GOOD_PASSWORD);

        assertThat(sql).anyMatch(s -> s.contains("NOSUPERUSER") && s.contains("NOBYPASSRLS"));
        assertThat(sql).contains("ALTER ROLE dashboard_public SET default_transaction_read_only = on");
        assertThat(sql).contains("GRANT SELECT ON applications, response_samples, status_events TO dashboard_public");
        assertThat(sql).noneMatch(s -> s.matches("(?i).*GRANT (INSERT|UPDATE|DELETE|ALL).*"));

        for (String table : List.of("applications", "status_events", "response_samples")) {
            assertThat(sql).contains("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY");
            assertThat(sql).anyMatch(s -> s.startsWith("CREATE POLICY public_read ON " + table + " FOR SELECT TO dashboard_public"));
        }
        assertThat(sql).anyMatch(s -> s.contains("ON applications") && s.contains("USING (public_visible IS TRUE)"));
    }
}
