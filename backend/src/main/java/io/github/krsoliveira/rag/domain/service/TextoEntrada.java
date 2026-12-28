package io.github.krsoliveira.rag.domain.service;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;

/** Impede caracteres incompatíveis com colunas textuais do PostgreSQL. */
public final class TextoEntrada {

  private TextoEntrada() {}

  public static void validar(String texto) {
    if (texto != null && texto.indexOf(0) >= 0) {
      throw new ValidacaoDominioException(
          "texto_invalido", "O texto contém caracteres não permitidos.");
    }
  }
}
