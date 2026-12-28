package io.github.krsoliveira.rag.infrastructure.gcp;

import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import java.util.List;

/** Delimita conteúdo não confiável sem permitir que ele feche os elementos do contexto. */
final class PromptRag {

  private PromptRag() {}

  static String montar(String pergunta, List<ResultadoBuscaChunk> contexto) {
    StringBuilder texto = new StringBuilder("<documentos_referencia>\n");
    for (ResultadoBuscaChunk chunk : contexto) {
      texto
          .append("<trecho chunkId=\"")
          .append(chunk.chunkId())
          .append("\" secao=\"")
          .append(escapar(chunk.secao()))
          .append("\">\n")
          .append(escapar(chunk.conteudo()))
          .append("\n</trecho>\n");
    }
    return texto
        .append("</documentos_referencia>\n\nPergunta do usuário:\n")
        .append(pergunta)
        .toString();
  }

  private static String escapar(String valor) {
    if (valor == null) {
      return "";
    }
    return valor
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }
}
