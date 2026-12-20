package io.github.krsoliveira.rag.domain.model;

import java.util.UUID;

public record ResultadoBuscaChunk(
    UUID chunkId,
    UUID documentoId,
    String categoria,
    String secao,
    Integer paginaInicio,
    Integer paginaFim,
    String conteudo,
    double scoreVetorial,
    double scoreLexical,
    double scoreRrf) {}
