package dev.shahirjalal.backend.dto;

import dev.shahirjalal.backend.enums.CheckType;
import dev.shahirjalal.backend.enums.Status;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Validated request body for creating/updating an application. Kept separate from
 * {@link dev.shahirjalal.backend.entity.ApplicationEntity} so persistence-only fields
 * (id, lastCheckedAt, lastStatusChangeAt) can never be set directly by a client.
 */
@Getter
@Setter
public class ApplicationRequest {

    @NotBlank(message = "Name is required")
    private String name;

    private String description;

    /** Optional public link, shown in the dashboard. */
    @Size(max = 255, message = "URL must be at most 255 characters")
    @Pattern(regexp = "^$|^https?://\\S+$", message = "URL must start with http:// or https://")
    private String url;

    /** Shown to visitors who aren't logged in. Defaults to false (private). */
    private Boolean publicVisible;

    @NotNull(message = "Port is required")
    @Min(value = 1, message = "Port must be between 1 and 65535")
    @Max(value = 65535, message = "Port must be between 1 and 65535")
    private Integer port;

    /** Optional, defaults to TCP. */
    private CheckType checkType;

    /** Only used for HTTP checks. Defaults to "/" when blank. */
    @Size(max = 255, message = "Health path must be at most 255 characters")
    @Pattern(regexp = "^$|^/\\S*$", message = "Health path must start with / and contain no spaces")
    private String healthPath;

    /** HTTP only. Comma-separated status codes that count as healthy; blank = any 2xx/3xx. */
    @Size(max = 100, message = "Healthy status codes must be at most 100 characters")
    @Pattern(regexp = "^\\s*$|^\\s*[1-5]\\d{2}(\\s*,\\s*[1-5]\\d{2})*\\s*$",
            message = "Healthy status codes must be 3-digit codes separated by commas, e.g. 401,403")
    private String healthyStatusCodes;

    /**
     * Optional on create — new applications start as UNKNOWN until the next health
     * check runs. If provided, it's treated as a manual override until the next check.
     */
    private Status status;
}
