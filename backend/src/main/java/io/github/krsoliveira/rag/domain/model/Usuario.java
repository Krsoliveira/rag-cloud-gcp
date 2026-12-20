package io.github.krsoliveira.rag.domain.model;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

public record Usuario(
    UUID id,
    String email,
    String nome,
    String senhaHash,
    boolean ativo,
    Instant senhaAlteradaEm,
    Instant criadoEm,
    Instant atualizadoEm) {

  public Usuario {
    if (id == null) {
      throw new ValidacaoDominioException("usuario_id_obrigatorio", "ID do usuário é obrigatório.");
    }
    if (email == null || email.isBlank() || !email.contains("@")) {
      throw new ValidacaoDominioException("email_invalido", "E-mail inválido.");
    }
    email = normalizarEmail(email);
    if (nome == null || nome.isBlank() || nome.trim().length() > 120) {
      throw new ValidacaoDominioException(
          "nome_invalido", "Nome deve ter entre 1 e 120 caracteres.");
    }
    nome = nome.trim();
    if (senhaHash == null || senhaHash.isBlank()) {
      throw new ValidacaoDominioException("senha_hash_obrigatorio", "Hash da senha é obrigatório.");
    }
  }

  public static String normalizarEmail(String email) {
    return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
  }
}
