package dev.shahirjalal.backend.dto;

import java.util.List;

/**
 * @param health "healthy", "unhealthy", "starting", or null when the container
 *               defines no healthcheck
 * @param ports  host port bindings; empty if nothing is published
 * @param project Docker Compose project name, or null for standalone containers
 */
public record DockerContainerInfo(
        String id,
        String name,
        String image,
        String state,
        String status,
        String health,
        List<PortBinding> ports,
        String project
) {

    /** @param ip host interface the port is bound to, e.g. "0.0.0.0" or "127.0.0.1" */
    public record PortBinding(String ip, int publicPort, int privatePort) {
    }
}
