package dev.shahirjalal.backend.dto;

/** Disk used by Docker's build cache. Both null when the Docker socket isn't available. */
public record DockerUsage(Long buildCacheBytes, Long buildCacheReclaimableBytes) {

    public static DockerUsage unavailable() {
        return new DockerUsage(null, null);
    }
}
