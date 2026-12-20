package io.github.krsoliveira.rag.domain.port;

import java.util.UUID;

public interface DocumentoStoragePort {

  String salvar(
      UUID usuarioId, UUID documentoId, String nomeSanitizado, byte[] conteudo, String contentType);

  byte[] baixar(UUID usuarioId, String storageUri);

  void removerSeExistir(UUID usuarioId, String storageUri);
}
