package io.github.krsoliveira.rag.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContextualizadorTabelaTest {

  @Test
  void associaCadaValorAoCabecalho() {
    String tabela = "| Ano | Receita |\n| --- | --- |\n| 2024 | 100 |\n| 2025 | 150 |";
    assertThat(ContextualizadorTabela.enriquecer(tabela))
        .startsWith(tabela)
        .contains("Ano: 2024; Receita: 100", "Ano: 2025; Receita: 150");
  }

  @Test
  void preservaTextoSemTabela() {
    assertThat(ContextualizadorTabela.enriquecer("Texto simples")).isEqualTo("Texto simples");
  }
}
