package dev.shahirjalal.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.shahirjalal.backend.dto.DockerContainerInfo;
import dev.shahirjalal.backend.dto.DockerUsage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Lists every container on the host via the Docker Engine API over its Unix socket
 * -- hand-rolled rather than pulling in a Docker client library, since this only
 * needs one read-only GET endpoint and a raw HTTP request over a socket is a few
 * dozen lines with zero new dependencies (JDK 16+ supports AF_UNIX natively).
 *
 * Requires /var/run/docker.sock bind-mounted into this container (read-only) --
 * see docker-compose.yml. Fails closed to an empty list if it's not there, so this
 * only degrades the container view instead of breaking the app.
 */
@Slf4j
@Service
public class DockerClientService {

    private static final Duration USAGE_CACHE_TTL = Duration.ofMinutes(5);

    private record CachedUsage(DockerUsage usage, Instant fetchedAt) {
    }

    private final String socketPath;

    private volatile CachedUsage cachedUsage;
    private final ObjectMapper objectMapper;

    public DockerClientService(
            @Value("${app.docker.socket-path:/var/run/docker.sock}") String socketPath,
            ObjectMapper objectMapper) {
        this.socketPath = socketPath;
        this.objectMapper = objectMapper;
    }

    public List<DockerContainerInfo> listContainers() {
        return get("/containers/json?all=true")
                .map(this::parseContainers)
                .orElse(List.of());
    }

    /**
     * Build cache size from /system/df. That call walks every image and volume, so it
     * can take a few seconds -- results are cached for {@link #USAGE_CACHE_TTL}.
     */
    public DockerUsage getUsage() {
        CachedUsage cached = cachedUsage;
        if (cached != null && cached.fetchedAt().plus(USAGE_CACHE_TTL).isAfter(Instant.now())) {
            return cached.usage();
        }
        DockerUsage usage = get("/system/df?type=build-cache")
                .map(this::parseUsage)
                .orElse(DockerUsage.unavailable());
        cachedUsage = new CachedUsage(usage, Instant.now());
        return usage;
    }

    /** Sends a GET to the Docker Engine API. Empty if the socket is missing or unreachable. */
    private Optional<String> get(String path) {

        Path socket = Path.of(socketPath);
        if (!Files.exists(socket)) {
            return Optional.empty();
        }

        try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(socket))) {

            String request = "GET " + path + " HTTP/1.1\r\n"
                    + "Host: localhost\r\n"
                    + "Accept: application/json\r\n"
                    + "Connection: close\r\n\r\n";

            channel.write(ByteBuffer.wrap(request.getBytes(StandardCharsets.UTF_8)));
            return Optional.of(extractBody(readFullResponse(channel)));

        } catch (IOException ex) {
            log.warn("Could not reach Docker socket at {}: {}", socketPath, ex.getMessage());
            return Optional.empty();
        }
    }

    List<DockerContainerInfo> parseContainers(String body) {

        List<DockerContainerInfo> containers = new ArrayList<>();

        try {
            JsonNode root = objectMapper.readTree(body);
            if (!root.isArray()) {
                return containers;
            }

            for (JsonNode node : root) {
                String id = node.path("Id").asText("");
                String status = node.path("Status").asText("");
                containers.add(new DockerContainerInfo(
                        id.length() > 12 ? id.substring(0, 12) : id,
                        firstName(node.path("Names")),
                        node.path("Image").asText("unknown"),
                        node.path("State").asText("unknown"),
                        status,
                        parseHealth(status),
                        parsePorts(node.path("Ports")),
                        node.path("Labels").path("com.docker.compose.project").asText(null)));
            }

        } catch (IOException ex) {
            log.warn("Could not parse Docker API response: {}", ex.getMessage());
        }

        return containers;
    }

    DockerUsage parseUsage(String body) {
        try {
            JsonNode cache = objectMapper.readTree(body).path("BuildCache");
            long total = 0;
            long reclaimable = 0;
            for (JsonNode entry : cache) {
                long size = entry.path("Size").asLong(0);
                total += size;
                if (!entry.path("InUse").asBoolean(false) && !entry.path("Shared").asBoolean(false)) {
                    reclaimable += size;
                }
            }
            return new DockerUsage(total, reclaimable);
        } catch (IOException ex) {
            log.warn("Could not parse Docker /system/df response: {}", ex.getMessage());
            return DockerUsage.unavailable();
        }
    }

    /** Docker appends "(healthy)", "(unhealthy)" or "(health: starting)" to Status. */
    private static String parseHealth(String status) {
        if (status.contains("(unhealthy)")) return "unhealthy";
        if (status.contains("(healthy)")) return "healthy";
        if (status.contains("(health: starting)")) return "starting";
        return null;
    }

    private static List<DockerContainerInfo.PortBinding> parsePorts(JsonNode portsNode) {
        Set<DockerContainerInfo.PortBinding> bindings = new LinkedHashSet<>();
        for (JsonNode port : portsNode) {
            if (port.hasNonNull("PublicPort")) {
                bindings.add(new DockerContainerInfo.PortBinding(
                        port.path("IP").asText(""),
                        port.path("PublicPort").asInt(),
                        port.path("PrivatePort").asInt()));
            }
        }
        return new ArrayList<>(bindings);
    }

    private String firstName(JsonNode namesNode) {

        if (namesNode.isArray() && !namesNode.isEmpty()) {
            String name = namesNode.get(0).asText();
            return name.startsWith("/") ? name.substring(1) : name;
        }

        return "unknown";
    }

    private String readFullResponse(SocketChannel channel) throws IOException {

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        ByteBuffer chunk = ByteBuffer.allocate(8192);

        int read;
        while ((read = channel.read(chunk)) != -1) {
            chunk.flip();
            buffer.write(chunk.array(), 0, chunk.limit());
            chunk.clear();
        }

        return buffer.toString(StandardCharsets.UTF_8);
    }

    private String extractBody(String response) {

        int headerEnd = response.indexOf("\r\n\r\n");
        if (headerEnd == -1) {
            return "[]";
        }

        String headers = response.substring(0, headerEnd);
        String rawBody = response.substring(headerEnd + 4);

        if (headers.toLowerCase(Locale.ROOT).contains("transfer-encoding: chunked")) {
            return dechunk(rawBody);
        }

        return rawBody;
    }

    /** Minimal HTTP chunked-transfer decoder -- Docker's API chunks responses by default. */
    private String dechunk(String chunkedBody) {

        StringBuilder result = new StringBuilder();
        int pos = 0;

        while (pos < chunkedBody.length()) {

            int lineEnd = chunkedBody.indexOf("\r\n", pos);
            if (lineEnd == -1) {
                break;
            }

            int size;
            try {
                size = Integer.parseInt(chunkedBody.substring(pos, lineEnd).trim(), 16);
            } catch (NumberFormatException ex) {
                break;
            }

            if (size == 0) {
                break;
            }

            int chunkStart = lineEnd + 2;
            int chunkEnd = Math.min(chunkStart + size, chunkedBody.length());
            result.append(chunkedBody, chunkStart, chunkEnd);
            pos = chunkEnd + 2;
        }

        return result.toString();
    }
}
