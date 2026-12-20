package io.github.krsoliveira.rag.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.domain.model.BlocoExtraido;
import io.github.krsoliveira.rag.domain.model.ChunkTexto;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChunkerEstruturadoTest {

  @Test
  void deveRetornarVazioParaDocumentoSemTextoUtil() {
    ChunkerEstruturado chunker = new ChunkerEstruturado(120, 20);

    assertThat(chunker.segmentar(List.of())).isEmpty();
    assertThat(chunker.segmentar(List.of(new BlocoExtraido(1, 1, null, "   \n\u0000\t  "))))
        .isEmpty();
  }

  @Test
  void deveRemoverByteNuloEPreservarAcentosPtBrEDeterminismo() {
    ChunkerEstruturado chunker = new ChunkerEstruturado(100, 15);
    String texto =
        "# Arquitetura\nConfiguração de índices vetoriais com precisão em português.\u0000";
    List<BlocoExtraido> blocos = List.of(new BlocoExtraido(1, 1, null, texto));

    List<ChunkTexto> r1 = chunker.segmentar(blocos);
    List<ChunkTexto> r2 = chunker.segmentar(blocos);

    assertThat(r1).hasSize(1);
    assertThat(r1.getFirst().secao()).isEqualTo("Arquitetura");
    assertThat(r1.getFirst().conteudo()).doesNotContain("\u0000").contains("precisão");
    assertThat(r1.getFirst().conteudoHash()).isEqualTo(r2.getFirst().conteudoHash());
  }

  @Test
  void deveDividirTabelaGrandeRepetindoCabecalhoEPreservarBlocoCodigo() {
    ChunkerEstruturado chunker = new ChunkerEstruturado(25, 0);
    String tabela =
        """
        # Métricas
        | Servico | Latencia | Status |
        | --- | --- | --- |
        | api-busca-vetorial | 45ms | OK |
        | api-ingestao-ocr | 810ms | OK |
        | api-embeddings-lote | 220ms | OK |
        | api-chat-gemini | 640ms | OK |
        """;

    List<ChunkTexto> chunksTabela =
        chunker.segmentar(List.of(new BlocoExtraido(2, 2, null, tabela)));
    assertThat(chunksTabela.size()).isGreaterThanOrEqualTo(2);
    assertThat(chunksTabela)
        .allSatisfy(c -> assertThat(c.conteudo()).startsWith("| Servico | Latencia | Status |"));

    String codigo =
        """
        # Exemplo
        ```java
        int x = 1;
        int y = 2;
        ```
        """;
    List<ChunkTexto> chunksCodigo =
        new ChunkerEstruturado(60, 0).segmentar(List.of(new BlocoExtraido(1, 1, null, codigo)));
    assertThat(chunksCodigo).hasSize(1);
    assertThat(chunksCodigo.getFirst().conteudo()).contains("```java").contains("```");
  }
}
