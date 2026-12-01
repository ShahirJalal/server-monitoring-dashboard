package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.dto.DockerContainerInfo;
import dev.shahirjalal.backend.dto.DockerUsage;
import dev.shahirjalal.backend.dto.HostMetricsResponse;
import dev.shahirjalal.backend.dto.ServerCheck;
import dev.shahirjalal.backend.dto.ServerCheck.Severity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Housekeeping checks for the host, built from data the backend can already see:
 * host metrics, the Docker API and the bind-mounted host filesystem. Each check is
 * skipped (rather than reported as a failure) when its data source is unavailable.
 */
@Service
public class ServerChecksService {

    /** 5 GiB. Sizes are shown in GiB to match the dashboard's host panel. */
    static final long BUILD_CACHE_WARN_BYTES = 5L * 1024 * 1024 * 1024;
    private static final double GIB = 1024.0 * 1024 * 1024;

    private static final Pattern DATABASE_IMAGE =
            Pattern.compile("(^|/)(postgres|mysql|mariadb|mongo|redis)(:|$)");
    private static final Pattern UPDATES =
            Pattern.compile("(\\d+) updates? can be applied immediately");
    private static final Pattern SECURITY_UPDATES =
            Pattern.compile("(\\d+) of these updates (?:is a|are) standard security update");

    private final HostMetricsService hostMetricsService;
    private final DockerClientService dockerClientService;
    private final String updatesFile;

    public ServerChecksService(
            HostMetricsService hostMetricsService,
            DockerClientService dockerClientService,
            @Value("${app.server-checks.updates-file:/host/update-notifier/updates-available}") String updatesFile) {
        this.hostMetricsService = hostMetricsService;
        this.dockerClientService = dockerClientService;
        this.updatesFile = updatesFile;
    }

    public List<ServerCheck> runAll() {

        List<ServerCheck> checks = new ArrayList<>();
        List<DockerContainerInfo> containers = dockerClientService.listContainers();

        diskCheck(hostMetricsService.getCurrent()).ifPresent(checks::add);
        if (!containers.isEmpty()) {
            checks.add(exposedDatabasesCheck(containers));
            checks.add(healthcheckCoverageCheck(containers));
        }
        readUpdatesFile().flatMap(ServerChecksService::updatesCheck).ifPresent(checks::add);
        buildCacheCheck(dockerClientService.getUsage()).ifPresent(checks::add);

        checks.sort(Comparator.comparing(ServerCheck::severity));
        return checks;
    }

    static Optional<ServerCheck> diskCheck(HostMetricsResponse metrics) {
        if (metrics.diskUsedBytes() == null || metrics.diskTotalBytes() == null || metrics.diskTotalBytes() == 0) {
            return Optional.empty();
        }
        long percent = Math.round(metrics.diskUsedBytes() * 100.0 / metrics.diskTotalBytes());
        Severity severity = percent >= 90 ? Severity.BAD : percent >= 70 ? Severity.WARN : Severity.OK;
        String title = severity == Severity.OK ? "Disk usage OK" : "Disk is filling up";
        return Optional.of(new ServerCheck("disk", severity, title, percent + "% of / used."));
    }

    /** Database ports published on every interface are reachable from the whole LAN, firewall or not. */
    static ServerCheck exposedDatabasesCheck(List<DockerContainerInfo> containers) {

        TreeSet<Integer> exposedPorts = new TreeSet<>();
        for (DockerContainerInfo container : containers) {
            if (!DATABASE_IMAGE.matcher(container.image().toLowerCase(Locale.ROOT)).find()) {
                continue;
            }
            for (DockerContainerInfo.PortBinding binding : container.ports()) {
                if (isAllInterfaces(binding.ip())) {
                    exposedPorts.add(binding.publicPort());
                }
            }
        }

        if (exposedPorts.isEmpty()) {
            return new ServerCheck("exposed-databases", Severity.OK,
                    "Databases not exposed", "No database ports are published on all interfaces.");
        }
        String ports = String.join(", ", exposedPorts.stream().map(String::valueOf).toList());
        return new ServerCheck("exposed-databases", Severity.BAD,
                "Databases exposed on LAN",
                (exposedPorts.size() > 1 ? "Ports " : "Port ") + ports
                        + " bound to 0.0.0.0. Docker bypasses ufw, so bind them to 127.0.0.1.");
    }

    static ServerCheck healthcheckCoverageCheck(List<DockerContainerInfo> containers) {

        List<DockerContainerInfo> running = containers.stream()
                .filter(c -> "running".equals(c.state()))
                .toList();
        List<String> unhealthy = running.stream()
                .filter(c -> "unhealthy".equals(c.health()))
                .map(DockerContainerInfo::name)
                .toList();
        long missing = running.stream().filter(c -> c.health() == null).count();

        if (!unhealthy.isEmpty()) {
            return new ServerCheck("healthchecks", Severity.BAD,
                    unhealthy.size() + " unhealthy container" + (unhealthy.size() > 1 ? "s" : ""),
                    String.join(", ", unhealthy));
        }
        if (missing > 0) {
            return new ServerCheck("healthchecks", Severity.WARN,
                    missing + (missing > 1 ? " containers lack" : " container lacks") + " a healthcheck",
                    "Out of " + running.size() + " running. Docker can't tell if they're actually working.");
        }
        return new ServerCheck("healthchecks", Severity.OK,
                "All containers healthy", running.size() + " running, all with passing healthchecks.");
    }

    /** Parses Ubuntu's update-notifier summary, e.g. "92 updates can be applied immediately." */
    static Optional<ServerCheck> updatesCheck(String text) {

        Matcher updates = UPDATES.matcher(text);
        if (!updates.find()) {
            // update-notifier writes an empty file when there is nothing to install.
            return text.isBlank()
                    ? Optional.of(new ServerCheck("updates", Severity.OK, "System up to date", "No pending updates."))
                    : Optional.empty();
        }

        int count = Integer.parseInt(updates.group(1));
        if (count == 0) {
            return Optional.of(new ServerCheck("updates", Severity.OK, "System up to date", "No pending updates."));
        }

        Matcher security = SECURITY_UPDATES.matcher(text);
        String detail = security.find()
                ? security.group(1) + " are security updates. Run sudo apt upgrade."
                : "Run sudo apt upgrade.";
        return Optional.of(new ServerCheck("updates", Severity.WARN,
                count + (count > 1 ? " package updates" : " package update") + " pending", detail));
    }

    static Optional<ServerCheck> buildCacheCheck(DockerUsage usage) {
        Long reclaimable = usage.buildCacheReclaimableBytes();
        if (reclaimable == null || reclaimable < BUILD_CACHE_WARN_BYTES) {
            return Optional.empty();
        }
        return Optional.of(new ServerCheck("build-cache", Severity.WARN,
                String.format(Locale.ROOT, "%.1f GB of build cache reclaimable", reclaimable / GIB),
                "Run docker builder prune."));
    }

    private Optional<String> readUpdatesFile() {
        try {
            Path file = Path.of(updatesFile);
            return Files.isReadable(file) ? Optional.of(Files.readString(file)) : Optional.empty();
        } catch (IOException | RuntimeException ex) {
            return Optional.empty();
        }
    }

    private static boolean isAllInterfaces(String ip) {
        return ip == null || ip.isEmpty() || "0.0.0.0".equals(ip) || "::".equals(ip);
    }
}
