package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.dto.DockerContainerInfo;
import dev.shahirjalal.backend.dto.DockerContainerInfo.PortBinding;
import dev.shahirjalal.backend.dto.DockerUsage;
import dev.shahirjalal.backend.dto.ServerCheck;
import dev.shahirjalal.backend.dto.ServerCheck.Severity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ServerChecksServiceTest {

    private static DockerContainerInfo container(String name, String image, String health, PortBinding... ports) {
        return new DockerContainerInfo("id", name, image, "running", "Up 5 days", health, List.of(ports), null);
    }

    @Test
    void databaseOnAllInterfaces_isFlagged_butLocalhostBindingIsNot() {

        ServerCheck check = ServerChecksService.exposedDatabasesCheck(List.of(
                container("db1", "postgres:16", null, new PortBinding("0.0.0.0", 5433, 5432)),
                container("db2", "postgres:16-alpine", null, new PortBinding("127.0.0.1", 5434, 5432)),
                container("web", "nginx:alpine", null, new PortBinding("0.0.0.0", 4200, 80))));

        assertThat(check.severity()).isEqualTo(Severity.BAD);
        assertThat(check.detail()).contains("5433").doesNotContain("5434").doesNotContain("4200");
    }

    @Test
    void noExposedDatabases_isOk() {
        ServerCheck check = ServerChecksService.exposedDatabasesCheck(List.of(
                container("db", "postgres:16", null, new PortBinding("127.0.0.1", 5433, 5432))));
        assertThat(check.severity()).isEqualTo(Severity.OK);
    }

    @Test
    void healthchecks_unhealthyBeatsMissing() {

        ServerCheck missing = ServerChecksService.healthcheckCoverageCheck(List.of(
                container("a", "x", "healthy"), container("b", "x", null)));
        assertThat(missing.severity()).isEqualTo(Severity.WARN);
        assertThat(missing.title()).isEqualTo("1 container lacks a healthcheck");

        ServerCheck unhealthy = ServerChecksService.healthcheckCoverageCheck(List.of(
                container("a", "x", "unhealthy"), container("b", "x", null)));
        assertThat(unhealthy.severity()).isEqualTo(Severity.BAD);
        assertThat(unhealthy.detail()).isEqualTo("a");
    }

    @Test
    void parsesUbuntuUpdateNotifierOutput() {

        String text = """

                Expanded Security Maintenance for Applications is not enabled.

                92 updates can be applied immediately.
                3 of these updates are standard security updates.
                To see these additional updates run: apt list --upgradable
                """;

        ServerCheck check = ServerChecksService.updatesCheck(text).orElseThrow();

        assertThat(check.severity()).isEqualTo(Severity.WARN);
        assertThat(check.title()).isEqualTo("92 package updates pending");
        assertThat(check.detail()).startsWith("3 are security updates");
    }

    @Test
    void emptyUpdatesFile_meansUpToDate() {
        assertThat(ServerChecksService.updatesCheck("").orElseThrow().severity()).isEqualTo(Severity.OK);
    }

    @Test
    void buildCache_onlyWarnsAboveThreshold() {
        assertThat(ServerChecksService.buildCacheCheck(new DockerUsage(1L, 1_000_000_000L))).isEmpty();
        assertThat(ServerChecksService.buildCacheCheck(DockerUsage.unavailable())).isEmpty();
        assertThat(ServerChecksService.buildCacheCheck(new DockerUsage(13_000_000_000L, 12_776_000_000L)))
                .hasValueSatisfying(c -> assertThat(c.title()).isEqualTo("11.9 GB of build cache reclaimable"));
    }
}
