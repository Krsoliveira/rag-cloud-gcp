package io.github.krsoliveira.rag.application.service;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.FiltroBuscaHibrida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort.TipoTarefaEmbedding;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import io.github.krsoliveira.rag.domain.service.TextoEntrada;
import java.util.List;
import java.util.UUID;

public class ConsultaHibridaService {

  private final EmbeddingPort embeddingPort;
  private final VectorStorePort vectorStorePort;
  private final int topKPadrao;
  private final int topKMaximo;
  private final int rrfK;

  public ConsultaHibridaService(
      EmbeddingPort embeddingPort,
      VectorStorePort vectorStorePort,
      int topKPadrao,
      int topKMaximo,
      int rrfK) {
    this.embeddingPort = embeddingPort;
    this.vectorStorePort = vectorStorePort;
    this.topKPadrao = topKPadrao;
    this.topKMaximo = topKMaximo;
    this.rrfK = rrfK;
  }

  public List<ResultadoBuscaChunk> buscar(
      UUID usuarioId, String pergunta, String categoria, Integer topKSolicitado) {
    if (usuarioId == null) {
      throw new ValidacaoDominioException(
          "usuario_id_obrigatorio", "ID do usuário é obrigatório na consulta.");
    }
    if (pergunta == null || pergunta.isBlank()) {
      throw new ValidacaoDominioException("consulta_vazia", "A pergunta não pode estar vazia.");
    }

    TextoEntrada.validar(pergunta);
    TextoEntrada.validar(categoria);

    int topKEfetivo = resolverTopK(topKSolicitado);
    FiltroBuscaHibrida filtro =
        new FiltroBuscaHibrida(
            usuarioId, pergunta, categoria, topKEfetivo, embeddingPort.versaoModelo(), rrfK);

    List<float[]> vetores =
        embeddingPort.gerarEmbeddings(
            List.of(filtro.consultaTexto()), TipoTarefaEmbedding.RETRIEVAL_QUERY);
    if (vetores == null || vetores.isEmpty() || vetores.getFirst() == null) {
      throw new IllegalStateException("Serviço de embeddings não retornou vetor para a consulta.");
    }

    float[] queryEmbedding = vetores.getFirst();
    if (queryEmbedding.length != embeddingPort.dimensao()) {
      throw new IllegalStateException(
          "Dimensão de embedding divergente da configurada: " + queryEmbedding.length);
    }

    return vectorStorePort.buscarHibrido(filtro, queryEmbedding);
  }

  private int resolverTopK(Integer topKSolicitado) {
    if (topKSolicitado == null || topKSolicitado <= 0) {
      return Math.min(topKPadrao, topKMaximo);
    }
    return Math.min(topKSolicitado, topKMaximo);
  }
}
