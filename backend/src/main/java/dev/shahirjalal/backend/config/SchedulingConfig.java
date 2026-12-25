package dev.shahirjalal.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Health checks, host metrics and response-time pruning all run on timers. Only the
 * admin deployment runs them: the public one just reads what they wrote, so it never
 * probes the host, writes rows or deletes old samples.
 */
@Configuration
@EnableScheduling
@Profile("!public")
public class SchedulingConfig {
}
