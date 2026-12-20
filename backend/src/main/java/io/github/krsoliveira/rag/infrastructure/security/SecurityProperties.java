package io.github.krsoliveira.rag.infrastructure.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(
    @NotBlank @Size(min = 32) String jwtSecret,
    @Min(60) long jwtAccessTtlSeconds,
    @Min(300) long jwtRefreshTtlSeconds,
    List<String> corsAllowedOrigins,
    @Min(1) int rateLimitAuthPerMinute) {}
