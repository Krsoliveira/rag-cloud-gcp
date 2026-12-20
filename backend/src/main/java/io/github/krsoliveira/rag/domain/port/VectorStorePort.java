package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.FiltroBuscaHibrida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import java.util.List;
import java.util.UUID;

public interface VectorStorePort {

  void substituirChunksDoDocumento(UUID usuarioId, UUID documentoId, List<DocumentoChunk> chunks);

  List<ResultadoBuscaChunk> buscarHibrido(FiltroBuscaHibrida filtro, float[] queryEmbedding);
}
