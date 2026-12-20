package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.Documento;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.domain.model.StatusDocumento;
import java.util.Optional;
import java.util.UUID;

public interface DocumentoRepositoryPort {

  Documento salvar(Documento documento);

  Optional<Documento> buscarPorIdEUsuario(UUID documentoId, UUID usuarioId);

  Optional<Documento> buscarPorSha256EUsuario(String sha256, UUID usuarioId);

  PaginaResultado<Documento> listarPorUsuarioPaginado(
      UUID usuarioId, String categoria, int pagina, int tamanho);

  void atualizarStatus(
      UUID usuarioId, UUID documentoId, StatusDocumento status, String mensagemErro);

  void removerPorIdEUsuario(UUID usuarioId, UUID documentoId);

  PaginaResultado<DocumentoChunk> listarChunksPorDocumentoEUsuario(
      UUID usuarioId, UUID documentoId, int pagina, int tamanho);
}
