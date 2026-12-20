package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.Usuario;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface TokenJwtPort {

  record ClaimsToken(UUID usuarioId, String email, Instant emitidoEm, Instant expiraEm) {}

  String gerarAccessToken(Usuario usuario, Instant agora);

  Optional<ClaimsToken> validarAccessToken(String token, Instant agora);

  long accessTtlSegundos();
}
