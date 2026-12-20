package io.github.krsoliveira.rag.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MensagemConversa(
    UUID id,
    UUID conversaId,
    UUID usuarioId,
    PapelMensagem papel,
    String conteudo,
    List<CitacaoPersistida> citacoes,
    Instant criadoEm) {

  public enum PapelMensagem {
    USUARIO,
    ASSISTENTE
  }

  public record CitacaoPersistida(
      UUID chunkId,
      UUID documentoId,
      String secao,
      Integer paginaInicio,
      Integer paginaFim,
      String trecho) {}

  public MensagemConversa {
    citacoes = citacoes == null ? List.of() : List.copyOf(citacoes);
  }
}
