package io.github.krsoliveira.rag.domain.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import org.junit.jupiter.api.Test;

class TextoEntradaTest {

  @Test
  void rejeitaNulEPermiteTextoNormal() {
    assertThatCode(() -> TextoEntrada.validar("Receita anual")).doesNotThrowAnyException();
    assertThatCode(() -> TextoEntrada.validar(null)).doesNotThrowAnyException();
    assertThatThrownBy(() -> TextoEntrada.validar("texto" + (char) 0))
        .isInstanceOf(ValidacaoDominioException.class);
  }
}
