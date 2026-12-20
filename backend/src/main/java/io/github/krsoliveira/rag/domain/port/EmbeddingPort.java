package io.github.krsoliveira.rag.domain.port;

import java.util.List;

public interface EmbeddingPort {

  enum TipoTarefaEmbedding {
    RETRIEVAL_DOCUMENT,
    RETRIEVAL_QUERY
  }

  List<float[]> gerarEmbeddings(List<String> textos, TipoTarefaEmbedding tipoTarefa);

  String versaoModelo();

  int dimensao();
}
