package io.github.krsoliveira.rag.infrastructure.security;

import java.util.UUID;

public record UsuarioAutenticado(UUID usuarioId, String email) {}
