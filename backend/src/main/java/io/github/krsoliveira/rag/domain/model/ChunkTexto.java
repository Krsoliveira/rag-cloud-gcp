package io.github.krsoliveira.rag.domain.model;

public record ChunkTexto(
    int chunkIndex,
    Integer paginaInicio,
    Integer paginaFim,
    String secao,
    String conteudo,
    String conteudoHash,
    int tokenCount) {}
