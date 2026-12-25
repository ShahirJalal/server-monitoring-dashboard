package dev.shahirjalal.backend.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Creates (or updates) the database role the public deployment logs in with, on
 * every startup of the admin backend -- after Hibernate has created the tables.
 *
 * The role can only SELECT the three tables the status board reads, and row-level
 * security limits it to rows of applications marked public. So even a fully
 * compromised public backend can't read private apps, let alone change anything.
 * The admin backend owns the tables, so the policies don't apply to it.
 *
 * Skipped when PUBLIC_DB_PASSWORD is blank (local dev, tests) or the database
 * isn't Postgres. A failure is logged rather than fatal: the admin dashboard keeps
 * working, and the public one simply can't log in until it's fixed.
 */
@Slf4j
@Component
@Profile("!public")
@Order(Ordered.LOWEST_PRECEDENCE)
public class PublicDbAccessSetup implements ApplicationRunner {

    static final String ROLE = "dashboard_public";

    /** Inlined into ALTER ROLE (DDL can't take bind parameters), so keep it to safe characters. */
    private static final Pattern SAFE_PASSWORD = Pattern.compile("^[A-Za-z0-9_-]{20,128}$");

    /** Table -> which of its rows the public role may see. */
    static final Map<String, String> VISIBLE_ROWS = Map.of(
            "applications", "public_visible IS TRUE",
            // The subquery is itself filtered by the policy above, so only public apps' ids come back.
            "status_events", "application_id IN (SELECT id FROM applications)",
            "response_samples", "application_id IN (SELECT id FROM applications)");

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final String password;

    public PublicDbAccessSetup(
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager,
            @Value("${app.public-db.password:}") String password) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {

        if (password == null || password.isBlank()) {
            log.info("PUBLIC_DB_PASSWORD not set, skipping the public database role");
            return;
        }
        if (!isSafePassword(password)) {
            log.error("PUBLIC_DB_PASSWORD must be 20-128 letters, digits, '-' or '_'; public database role not set up");
            return;
        }

        try {
            if (!isPostgres()) {
                log.info("Not running on Postgres, skipping the public database role");
                return;
            }
            transactionTemplate.executeWithoutResult(status -> statements(password).forEach(jdbcTemplate::execute));
            log.info("Public read-only database role '{}' is set up", ROLE);
        } catch (DataAccessException ex) {
            // Only the root cause: Spring's own message would include the SQL, password and all.
            log.error("Could not set up the public database role: {}", ex.getMostSpecificCause().getMessage());
        }
    }

    static boolean isSafePassword(String password) {
        return password != null && SAFE_PASSWORD.matcher(password).matches();
    }

    private boolean isPostgres() {
        String product = jdbcTemplate.execute(
                (ConnectionCallback<String>) connection -> connection.getMetaData().getDatabaseProductName());
        return "PostgreSQL".equalsIgnoreCase(product);
    }

    /** Idempotent: safe to run on every startup, and re-applies the password if it changed. */
    static List<String> statements(String password) {

        List<String> sql = new ArrayList<>(List.of(
                "DO $$ BEGIN IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '" + ROLE + "') "
                        + "THEN CREATE ROLE " + ROLE + "; END IF; END $$",
                "ALTER ROLE " + ROLE + " WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS "
                        + "CONNECTION LIMIT 10 PASSWORD '" + password + "'",
                "ALTER ROLE " + ROLE + " SET default_transaction_read_only = on",
                "REVOKE ALL ON ALL TABLES IN SCHEMA public FROM " + ROLE,
                "REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM " + ROLE,
                "GRANT USAGE ON SCHEMA public TO " + ROLE,
                "GRANT SELECT ON " + String.join(", ", VISIBLE_ROWS.keySet().stream().sorted().toList()) + " TO " + ROLE));

        VISIBLE_ROWS.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            String table = entry.getKey();
            sql.add("ALTER TABLE " + table + " ENABLE ROW LEVEL SECURITY");
            sql.add("DROP POLICY IF EXISTS public_read ON " + table);
            sql.add("CREATE POLICY public_read ON " + table + " FOR SELECT TO " + ROLE + " USING (" + entry.getValue() + ")");
        });
        return sql;
    }
}
