package io.github.krsoliveira.rag.domain.model;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import java.util.UUID;

public record FiltroBuscaHibrida(
    UUID usuarioId,
    String consultaTexto,
    String categoria,
    int topK,
    String embeddingModelVersion,
    int rrfK) {

  public FiltroBuscaHibrida {
    if (usuarioId == null) {
      throw new ValidacaoDominioException(
          "usuario_id_obrigatorio", "ID do usuário é obrigatório na busca.");
    }
    if (consultaTexto == null || consultaTexto.isBlank()) {
      throw new ValidacaoDominioException("consulta_vazia", "A consulta não pode estar vazia.");
    }
    if (topK < 1) {
      throw new ValidacaoDominioException("top_k_invalido", "topK deve ser maior ou igual a 1.");
    }
    if (embeddingModelVersion == null || embeddingModelVersion.isBlank()) {
      throw new ValidacaoDominioException(
          "embedding_versao_obrigatoria", "Versão do modelo de embedding é obrigatória.");
    }
    if (rrfK < 1) {
      throw new ValidacaoDominioException(
          "rrf_k_invalido", "Parâmetro rrfK deve ser maior ou igual a 1.");
    }
    categoria = (categoria == null || categoria.isBlank()) ? null : categoria.trim();
    consultaTexto = consultaTexto.trim();
  }
}
