package io.github.krsoliveira.rag.infrastructure.gcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class DocumentAiLayoutFormatterTest {

  @Test
  void preservaCabecalhoCelulasEPagina() {
    var documento =
        JsonMapper.builder()
            .build()
            .readTree(
                """
                {"documentLayout":{"blocks":[
                  {"pageSpan":{"pageStart":2},"tableBlock":{
                    "headerRows":[{"cells":[{"blocks":[{"textBlock":{"text":"Ano"}}]},
                                            {"blocks":[{"textBlock":{"text":"Receita"}}]}]}],
                    "bodyRows":[{"cells":[{"blocks":[{"textBlock":{"text":"2024"}}]},
                                          {"blocks":[{"textBlock":{"text":"100"}}]}]}]
                  }}
                ]}}
                """);
    var paginas = DocumentAiLayoutFormatter.formatar(documento, 15);
    assertThat(paginas).hasSize(1);
    assertThat(paginas.getFirst().numeroPagina()).isEqualTo(17);
    assertThat(paginas.getFirst().texto())
        .contains("| Ano | Receita |", "| --- | --- |", "| 2024 | 100 |");
  }

  @Test
  void sinalizaCelulasMescladas() {
    var documento =
        JsonMapper.builder()
            .build()
            .readTree(
                """
                {"documentLayout":{"blocks":[{"tableBlock":{"bodyRows":[
                  {"cells":[{"colSpan":2,"blocks":[{"textBlock":{"text":"Total"}}]}]}
                ]}}]}}
                """);
    assertThat(DocumentAiLayoutFormatter.formatar(documento, 0).getFirst().texto())
        .contains("células mescladas", "Total");
  }
}
