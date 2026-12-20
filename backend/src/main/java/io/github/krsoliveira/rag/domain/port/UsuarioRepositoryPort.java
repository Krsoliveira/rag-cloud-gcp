package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.Usuario;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UsuarioRepositoryPort {

  Usuario salvar(Usuario usuario);

  Optional<Usuario> buscarPorEmail(String emailNormalizado);

  Optional<Usuario> buscarPorId(UUID usuarioId);

  void atualizarSenhaHash(UUID usuarioId, String novoHash, Instant senhaAlteradaEm);
}
