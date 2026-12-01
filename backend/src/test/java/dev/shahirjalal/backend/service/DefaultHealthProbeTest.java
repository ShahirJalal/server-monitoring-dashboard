package dev.shahirjalal.backend.service;

import com.sun.net.httpserver.HttpServer;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.enums.CheckType;
import dev.shahirjalal.backend.enums.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against a real in-process HTTP server rather than mocks. */
class DefaultHealthProbeTest {

    private HttpServer server;
    private int port;
    private final DefaultHealthProbe probe = new DefaultHealthProbe(1000, 1500, 300);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/broken", exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        server.createContext("/slow", exchange -> {
            sleep(500);
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.createContext("/hang", exchange -> {
            sleep(3000);
            exchange.close();
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private ApplicationEntity http(String path) {
        return ApplicationEntity.builder().port(port).checkType(CheckType.HTTP).healthPath(path).build();
    }

    @Test
    void http2xx_isRunning() {
        ProbeResult result = probe.probe("127.0.0.1", http("/ok"));
        assertThat(result.status()).isEqualTo(Status.RUNNING);
        assertThat(result.responseMs()).isNotNull();
        assertThat(result.detail()).startsWith("HTTP 200");
    }

    @Test
    void httpError_isDegraded() {
        ProbeResult result = probe.probe("127.0.0.1", http("/broken"));
        assertThat(result.status()).isEqualTo(Status.DEGRADED);
        assertThat(result.detail()).startsWith("HTTP 503");
    }

    @Test
    void customHealthyCodes_acceptListedCodes_andRejectEverythingElse() {

        // e.g. a backend that answers 401 to anonymous requests: alive, just locked.
        ApplicationEntity expects503 = http("/broken");
        expects503.setHealthyStatusCodes("401,503");
        assertThat(probe.probe("127.0.0.1", expects503).status()).isEqualTo(Status.RUNNING);

        // With a custom list, even a 200 is unexpected (e.g. an SPA fallback page).
        ApplicationEntity expects401 = http("/ok");
        expects401.setHealthyStatusCodes("401");
        assertThat(probe.probe("127.0.0.1", expects401).status()).isEqualTo(Status.DEGRADED);
    }

    @Test
    void parseCodes_handlesBlankAndSpacing() {
        assertThat(DefaultHealthProbe.parseCodes(null)).isEmpty();
        assertThat(DefaultHealthProbe.parseCodes(" ")).isEmpty();
        assertThat(DefaultHealthProbe.parseCodes("401, 403")).containsExactlyInAnyOrder(401, 403);
    }

    @Test
    void slowResponse_isDegraded() {
        ProbeResult result = probe.probe("127.0.0.1", http("/slow"));
        assertThat(result.status()).isEqualTo(Status.DEGRADED);
        assertThat(result.detail()).endsWith("(slow)");
    }

    @Test
    void noResponse_isDegraded() {
        ProbeResult result = probe.probe("127.0.0.1", http("/hang"));
        assertThat(result.status()).isEqualTo(Status.DEGRADED);
        assertThat(result.responseMs()).isNull();
    }

    @Test
    void closedPort_isStopped_forBothCheckTypes() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        ApplicationEntity httpApp = ApplicationEntity.builder().port(closedPort).checkType(CheckType.HTTP).build();
        ApplicationEntity tcpApp = ApplicationEntity.builder().port(closedPort).build();

        assertThat(probe.probe("127.0.0.1", httpApp).status()).isEqualTo(Status.STOPPED);
        assertThat(probe.probe("127.0.0.1", tcpApp).status()).isEqualTo(Status.STOPPED);
    }

    @Test
    void tcpCheck_onOpenPort_isRunning_evenWithoutCheckType() {
        ApplicationEntity legacyRow = ApplicationEntity.builder().port(port).checkType(null).build();
        assertThat(probe.probe("127.0.0.1", legacyRow).status()).isEqualTo(Status.RUNNING);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
