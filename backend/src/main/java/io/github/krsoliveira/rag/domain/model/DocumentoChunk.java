package io.github.krsoliveira.rag.domain.model;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import java.util.UUID;

public record DocumentoChunk(
    UUID id,
    UUID documentoId,
    UUID usuarioId,
    String categoria,
    int chunkIndex,
    Integer paginaInicio,
    Integer paginaFim,
    String secao,
    String conteudo,
    String conteudoHash,
    int tokenCount,
    float[] embedding,
    String embeddingModelVersion) {

  public DocumentoChunk {
    if (id == null) {
      throw new ValidacaoDominioException("chunk_id_obrigatorio", "ID do chunk é obrigatório.");
    }
    if (documentoId == null) {
      throw new ValidacaoDominioException(
          "documento_id_obrigatorio", "ID do documento é obrigatório.");
    }
    if (usuarioId == null) {
      throw new ValidacaoDominioException("usuario_id_obrigatorio", "ID do usuário é obrigatório.");
    }
    if (categoria == null || categoria.isBlank()) {
      throw new ValidacaoDominioException(
          "categoria_obrigatoria", "Categoria do chunk é obrigatória.");
    }
    if (chunkIndex < 0) {
      throw new ValidacaoDominioException(
          "chunk_index_invalido", "Índice do chunk não pode ser negativo.");
    }
    if (paginaInicio != null && paginaFim != null && paginaFim < paginaInicio) {
      throw new ValidacaoDominioException(
          "paginas_invalidas", "Página final deve ser maior ou igual à inicial.");
    }
    if (conteudo == null || conteudo.isBlank()) {
      throw new ValidacaoDominioException(
          "conteudo_chunk_vazio", "Conteúdo do chunk não pode ser vazio.");
    }
    if (conteudoHash == null || conteudoHash.length() != 64) {
      throw new ValidacaoDominioException(
          "conteudo_hash_invalido", "Hash SHA-256 do chunk deve possuir 64 caracteres.");
    }
    if (tokenCount <= 0) {
      throw new ValidacaoDominioException(
          "token_count_invalido", "Contagem de tokens deve ser positiva.");
    }
    if (embedding == null || embedding.length == 0) {
      throw new ValidacaoDominioException(
          "embedding_obrigatorio", "Vetor de embedding é obrigatório.");
    }
    embedding = embedding.clone();
    for (float valor : embedding) {
      if (!Float.isFinite(valor)) {
        throw new ValidacaoDominioException(
            "embedding_valor_invalido", "Embedding não pode conter NaN ou Infinity.");
      }
    }
    if (embeddingModelVersion == null || embeddingModelVersion.isBlank()) {
      throw new ValidacaoDominioException(
          "embedding_versao_obrigatoria", "Versão do modelo de embedding é obrigatória.");
    }
  }

  @Override
  public float[] embedding() {
    return embedding.clone();
  }
}
