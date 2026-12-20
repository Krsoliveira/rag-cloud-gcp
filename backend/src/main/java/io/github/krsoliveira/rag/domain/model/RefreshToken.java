package io.github.krsoliveira.rag.domain.model;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import java.time.Instant;
import java.util.UUID;

public record RefreshToken(
    UUID id,
    UUID usuarioId,
    String tokenHash,
    Instant expiraEm,
    Instant revogadoEm,
    Instant criadoEm) {

  public RefreshToken {
    if (id == null || usuarioId == null) {
      throw new ValidacaoDominioException(
          "refresh_token_id_obrigatorio", "IDs do refresh token são obrigatórios.");
    }
    if (tokenHash == null || tokenHash.length() != 64) {
      throw new ValidacaoDominioException(
          "refresh_token_hash_invalido", "Hash do refresh token deve ter 64 caracteres.");
    }
    if (expiraEm == null) {
      throw new ValidacaoDominioException(
          "refresh_token_expiracao_obrigatoria", "Expiração do refresh token é obrigatória.");
    }
  }

  public boolean estaAtivo(Instant agora) {
    return revogadoEm == null && expiraEm.isAfter(agora);
  }
}
