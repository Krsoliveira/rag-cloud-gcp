package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.RefreshToken;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepositoryPort {

  void salvar(RefreshToken refreshToken);

  Optional<RefreshToken> buscarPorHash(String tokenHash);

  /** Retorna se o token foi revogado por esta operação. */
  boolean revogarPorId(UUID tokenId, Instant revogadoEm);

  void revogarTodosDoUsuario(UUID usuarioId, Instant revogadoEm);
}
