package io.github.krsoliveira.rag.infrastructure.config;

import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.cloud")
public record CloudProperties(@Pattern(regexp = "local|gcp") String provider) {}
