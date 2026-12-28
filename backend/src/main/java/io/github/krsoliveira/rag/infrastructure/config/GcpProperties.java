package io.github.krsoliveira.rag.infrastructure.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.gcp")
public record GcpProperties(
    String projectId,
    String location,
    String credentialsPath,
    String storageBucket,
    String documentAiLocation,
    String documentAiProcessorId,
    String tasksQueue,
    String tasksLocation,
    String tasksWorkerUrl,
    String tasksServiceAccountEmail,
    String embeddingModel,
    String geminiModel,
    String geminiLocation,
    @Min(5) int httpTimeoutSeconds) {}
