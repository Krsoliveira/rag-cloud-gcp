package io.github.krsoliveira.rag.infrastructure.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.ingest")
public record IngestProperties(
    boolean syncLocal, @NotBlank String localStorageDir, String workerToken) {}
