package io.github.krsoliveira.rag.domain.model;

import java.time.Instant;
import java.util.UUID;

public record Conversa(
    UUID id, UUID usuarioId, String titulo, Instant criadoEm, Instant atualizadoEm) {}
