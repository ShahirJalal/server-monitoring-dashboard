package dev.shahirjalal.backend.service;

import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.enums.CheckType;
import dev.shahirjalal.backend.enums.Status;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

/**
 * TCP checks: can we open a connection to the port?
 *
 * HTTP checks: GET http://host:port/healthPath.
 *   - 2xx/3xx (or one of the app's healthyStatusCodes) within the slow threshold -> RUNNING
 *   - any other status, slow, or no reply -> DEGRADED (something is listening but unhealthy)
 *   - connection refused / connect timeout -> STOPPED
 */
@Component
public class DefaultHealthProbe implements HealthProbe {

    private final int connectTimeoutMs;
    private final int requestTimeoutMs;
    private final int slowThresholdMs;
    private final HttpClient httpClient;

    public DefaultHealthProbe(
            @Value("${app.health-check.timeout-ms:2000}") int connectTimeoutMs,
            @Value("${app.health-check.http-timeout-ms:5000}") int requestTimeoutMs,
            @Value("${app.health-check.slow-ms:2000}") int slowThresholdMs) {
        this.connectTimeoutMs = connectTimeoutMs;
        this.requestTimeoutMs = requestTimeoutMs;
        this.slowThresholdMs = slowThresholdMs;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                // Plain HTTP/1.1: the default HTTP/2 mode sends an h2c Upgrade header on
                // http:// URLs, which some servers mishandle.
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public ProbeResult probe(String host, ApplicationEntity application) {
        return application.effectiveCheckType() == CheckType.HTTP
                ? probeHttp(host, application.getPort(), application.getHealthPath(),
                        parseCodes(application.getHealthyStatusCodes()))
                : probeTcp(host, application.getPort());
    }

    private ProbeResult probeTcp(String host, int port) {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            int elapsed = elapsedMs(start);
            return new ProbeResult(Status.RUNNING, elapsed, "Port open in " + elapsed + "ms");
        } catch (Exception ex) {
            return new ProbeResult(Status.STOPPED, null, "Nothing listening on port " + port);
        }
    }

    /** "401,403" -> {401, 403}; null/blank -> empty, meaning "any 2xx/3xx". */
    static Set<Integer> parseCodes(String codes) {
        if (codes == null || codes.isBlank()) {
            return Set.of();
        }
        Set<Integer> parsed = new HashSet<>();
        for (String code : codes.split(",")) {
            try {
                parsed.add(Integer.parseInt(code.trim()));
            } catch (NumberFormatException ignored) {
                // Validated on the way in; skip anything odd in older rows.
            }
        }
        return parsed;
    }

    private ProbeResult probeHttp(String host, int port, String healthPath, Set<Integer> healthyCodes) {

        String path = healthPath == null || healthPath.isBlank() ? "/" : healthPath;
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder()
                    .uri(URI.create("http://" + host + ":" + port + path))
                    .timeout(Duration.ofMillis(requestTimeoutMs))
                    .header("User-Agent", "server-monitoring-dashboard")
                    .GET()
                    .build();
        } catch (IllegalArgumentException ex) {
            return new ProbeResult(Status.STOPPED, null, "Invalid health URL");
        }

        long start = System.nanoTime();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int elapsed = elapsedMs(start);
            int code = response.statusCode();
            String detail = "HTTP " + code + " in " + elapsed + "ms";

            boolean healthy = healthyCodes.isEmpty() ? code < 400 : healthyCodes.contains(code);
            if (!healthy) {
                return new ProbeResult(Status.DEGRADED, elapsed, detail);
            }
            if (elapsed > slowThresholdMs) {
                return new ProbeResult(Status.DEGRADED, elapsed, detail + " (slow)");
            }
            return new ProbeResult(Status.RUNNING, elapsed, detail);

        } catch (HttpConnectTimeoutException | ConnectException ex) {
            return new ProbeResult(Status.STOPPED, null, "Nothing listening on port " + port);
        } catch (HttpTimeoutException ex) {
            return new ProbeResult(Status.DEGRADED, null, "No response within " + requestTimeoutMs + "ms");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new ProbeResult(Status.STOPPED, null, "Check interrupted");
        } catch (Exception ex) {
            // e.g. the port speaks something other than HTTP: it's up, just not healthy.
            return new ProbeResult(Status.DEGRADED, null, "Bad HTTP response: " + ex.getClass().getSimpleName());
        }
    }

    private static int elapsedMs(long startNanos) {
        return (int) Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
    }
}
