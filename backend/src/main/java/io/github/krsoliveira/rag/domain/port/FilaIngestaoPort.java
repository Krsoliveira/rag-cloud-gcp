package io.github.krsoliveira.rag.domain.port;

import java.util.UUID;

public interface FilaIngestaoPort {

  void enfileirarIngestao(UUID usuarioId, UUID documentoId, int versao, String chaveIdempotencia);
}
