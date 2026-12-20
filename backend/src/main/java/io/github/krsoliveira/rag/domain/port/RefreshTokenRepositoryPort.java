package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.RefreshToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepositoryPort {

  void salvar(RefreshToken refreshToken);

  Optional<RefreshToken> buscarPorHash(String tokenHash);

  void revogarPorId(UUID tokenId, Instant revogadoEm);

  void revogarTodosDoUsuario(UUID usuarioId, Instant revogadoEm);
}
