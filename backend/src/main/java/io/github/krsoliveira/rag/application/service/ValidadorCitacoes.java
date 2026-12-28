package io.github.krsoliveira.rag.application.service;

import io.github.krsoliveira.rag.domain.model.MensagemConversa.CitacaoPersistida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort.CitacaoGerada;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Valida as citações do modelo contra os trechos efetivamente recuperados. */
final class ValidadorCitacoes {

  private ValidadorCitacoes() {}

  static List<CitacaoPersistida> validar(
      List<CitacaoGerada> citacoesModelo, List<ResultadoBuscaChunk> chunks) {
    if (citacoesModelo == null || citacoesModelo.isEmpty()) {
      return List.of();
    }
    Map<UUID, ResultadoBuscaChunk> porId = new LinkedHashMap<>();
    for (ResultadoBuscaChunk chunk : chunks) {
      porId.put(chunk.chunkId(), chunk);
    }
    List<CitacaoPersistida> validas = new ArrayList<>();
    for (CitacaoGerada c : citacoesModelo) {
      if (c == null || c.chunkId() == null) {
        continue;
      }
      ResultadoBuscaChunk real = porId.get(c.chunkId());
      if (real == null) {
        continue;
      }
      if (c.trecho() != null
          && !c.trecho().isBlank()
          && !trechoPertenceAoConteudo(real.conteudo(), c.trecho())) {
        continue;
      }
      String trecho =
          (c.trecho() == null || c.trecho().isBlank())
              ? truncarTrecho(real.conteudo())
              : c.trecho().trim();
      validas.add(
          new CitacaoPersistida(
              real.chunkId(),
              real.documentoId(),
              real.secao(),
              real.paginaInicio(),
              real.paginaFim(),
              trecho));
    }
    return validas;
  }

  private static String truncarTrecho(String texto) {
    return texto.length() > 240 ? texto.substring(0, 240) + "..." : texto;
  }

  private static String normalizarEspacos(String texto) {
    return texto.trim().replaceAll("\\s+", " ");
  }

  private static boolean trechoPertenceAoConteudo(String conteudo, String trecho) {
    String citado = normalizarEspacos(trecho).replaceFirst("(?:\\.\\.\\.|…)$", "").trim();
    return !citado.isEmpty() && normalizarEspacos(conteudo).contains(citado);
  }
}
