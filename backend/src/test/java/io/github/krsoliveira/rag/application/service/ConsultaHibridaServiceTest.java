package io.github.krsoliveira.rag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.FiltroBuscaHibrida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort.TipoTarefaEmbedding;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConsultaHibridaServiceTest {

  @Test
  void deveRejeitarUsuarioNulo() {
    ConsultaHibridaService service = criarService(new EmbeddingFake(4, 4), new VectorStoreFake());

    assertThatThrownBy(() -> service.buscar(null, "consulta válida", null, 5))
        .isInstanceOf(ValidacaoDominioException.class)
        .hasMessageContaining("usuário");
  }

  @Test
  void deveRejeitarPerguntaVazia() {
    ConsultaHibridaService service = criarService(new EmbeddingFake(4, 4), new VectorStoreFake());

    assertThatThrownBy(() -> service.buscar(UuidV7.gerar(), "   ", null, 5))
        .isInstanceOf(ValidacaoDominioException.class)
        .hasMessageContaining("pergunta");
  }

  @Test
  void deveAplicarTetoTopKMaximoEUsarRetrievalQuery() {
    EmbeddingFake embeddingPort = new EmbeddingFake(4, 4);
    VectorStoreFake vectorStorePort = new VectorStoreFake();
    ConsultaHibridaService service =
        new ConsultaHibridaService(embeddingPort, vectorStorePort, 8, 12, 60);
    UUID usuarioId = UuidV7.gerar();

    service.buscar(usuarioId, "busca híbrida", "estudos", 99);

    assertThat(embeddingPort.ultimaTarefa).isEqualTo(TipoTarefaEmbedding.RETRIEVAL_QUERY);
    assertThat(vectorStorePort.ultimoFiltro.topK()).isEqualTo(12);
    assertThat(vectorStorePort.ultimoFiltro.usuarioId()).isEqualTo(usuarioId);
    assertThat(vectorStorePort.ultimoFiltro.categoria()).isEqualTo("estudos");
    assertThat(vectorStorePort.ultimoFiltro.rrfK()).isEqualTo(60);
  }

  @Test
  void deveRejeitarEmbeddingComDimensaoDivergente() {
    ConsultaHibridaService service = criarService(new EmbeddingFake(4, 3), new VectorStoreFake());

    assertThatThrownBy(() -> service.buscar(UuidV7.gerar(), "consulta válida", null, 5))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Dimensão");
  }

  private ConsultaHibridaService criarService(
      EmbeddingPort embeddingPort, VectorStorePort vectorStorePort) {
    return new ConsultaHibridaService(embeddingPort, vectorStorePort, 8, 20, 60);
  }

  private static final class EmbeddingFake implements EmbeddingPort {
    private final int dimensaoDeclarada;
    private final int dimensaoRetornada;
    private TipoTarefaEmbedding ultimaTarefa;

    private EmbeddingFake(int dimensaoDeclarada, int dimensaoRetornada) {
      this.dimensaoDeclarada = dimensaoDeclarada;
      this.dimensaoRetornada = dimensaoRetornada;
    }

    @Override
    public List<float[]> gerarEmbeddings(List<String> textos, TipoTarefaEmbedding tipoTarefa) {
      this.ultimaTarefa = tipoTarefa;
      float[] vetor = new float[dimensaoRetornada];
      vetor[0] = 1.0f;
      return List.of(vetor);
    }

    @Override
    public String versaoModelo() {
      return "fake-model:4";
    }

    @Override
    public int dimensao() {
      return dimensaoDeclarada;
    }
  }

  private static final class VectorStoreFake implements VectorStorePort {
    private FiltroBuscaHibrida ultimoFiltro;

    @Override
    public void substituirChunksDoDocumento(
        UUID usuarioId, UUID documentoId, List<DocumentoChunk> chunks) {}

    @Override
    public List<ResultadoBuscaChunk> buscarHibrido(
        FiltroBuscaHibrida filtro, float[] queryEmbedding) {
      this.ultimoFiltro = filtro;
      return List.of();
    }
  }
}
