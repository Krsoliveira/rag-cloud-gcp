package io.github.krsoliveira.rag.infrastructure.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.rag")
public record RagProperties(
    @NotBlank String embeddingModelVersion,
    @Min(64) int embeddingDimension,
    @Min(50) int chunkMaxTokens,
    @Min(0) int chunkOverlapTokens,
    @Min(1) int retrievalTopKDefault,
    @Min(1) int retrievalTopKMax,
    @Min(1) int hybridRrfK,
    @DecimalMin("0.0") @DecimalMax("1.0") double policyGateMinVectorScore) {}
