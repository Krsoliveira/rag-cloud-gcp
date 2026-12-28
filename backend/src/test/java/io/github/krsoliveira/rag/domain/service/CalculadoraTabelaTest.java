package io.github.krsoliveira.rag.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CalculadoraTabelaTest {

  private static final String PERGUNTA =
      "Qual foi o crescimento percentual de 2024 para 2025 na coluna Receita?";
  private static final String TABELA =
      """
      | Ano | Receita |
      | --- | --- |
      | 2024 | R$ 100.000,00 |
      | 2025 | R$ 150.000,00 |
      """;

  private ResultadoBuscaChunk trecho(String texto) {
    return new ResultadoBuscaChunk(
        UUID.randomUUID(), UUID.randomUUID(), "geral", "Receitas", 2, 2, texto, 0.9, 0.5, 0.03);
  }

  @Test
  void calculaPercentualComEvidenciaDaTabela() {
    var chunk = trecho(TABELA);
    var resultado = CalculadoraTabela.calcular(PERGUNTA, List.of(chunk)).orElseThrow();
    assertThat(resultado.resposta()).contains("50 %");
    assertThat(resultado.citacao().chunkId()).isEqualTo(chunk.chunkId());
    assertThat(resultado.citacao().trecho()).contains("2024", "2025", "Receita");
  }

  @Test
  void recusaAmbiguidadeEBaseZero() {
    assertThat(CalculadoraTabela.calcular(PERGUNTA, List.of(trecho(TABELA), trecho(TABELA))))
        .isEmpty();
    assertThat(
            CalculadoraTabela.calcular(
                PERGUNTA, List.of(trecho(TABELA.replace("100.000,00", "0")))))
        .isEmpty();
  }

  @Test
  void somaEMediaUsamValoresDaColuna() {
    var chunks = List.of(trecho(TABELA));
    assertThat(
            CalculadoraTabela.calcular("Qual é a soma entre 2024 e 2025 na coluna Receita?", chunks)
                .orElseThrow()
                .resposta())
        .contains("250.000");
    assertThat(
            CalculadoraTabela.calcular(
                    "Qual é a média entre 2024 e 2025 na coluna Receita?", chunks)
                .orElseThrow()
                .resposta())
        .contains("125.000");
  }

  @Test
  void recusaUnidadesDiferentesELinhasAusentes() {
    assertThat(
            CalculadoraTabela.calcular(
                PERGUNTA, List.of(trecho(TABELA.replace("R$ 150.000,00", "150%")))))
        .isEmpty();
    assertThat(
            CalculadoraTabela.calcular(PERGUNTA, List.of(trecho(TABELA.replace("2025", "2026")))))
        .isEmpty();
  }
}
