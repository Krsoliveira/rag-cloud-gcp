package io.github.krsoliveira.rag.infrastructure.local;

import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "local")
public class LocalGeradorRespostaAdapter implements GeradorRespostaPort {

  private static final int MAX_CITACOES = 3;

  @Override
  public RespostaFundamentada gerarResposta(String pergunta, List<ResultadoBuscaChunk> contexto) {
    if (contexto == null || contexto.isEmpty()) {
      return new RespostaFundamentada(
          "Não encontrei evidências suficientes para responder.", List.of(), false);
    }
    List<ResultadoBuscaChunk> selecionados =
        contexto.subList(0, Math.min(MAX_CITACOES, contexto.size()));
    List<CitacaoGerada> citacoes =
        selecionados.stream()
            .map(c -> new CitacaoGerada(c.chunkId(), truncar(c.conteudo(), 200)))
            .toList();

    ResultadoBuscaChunk principal = selecionados.getFirst();
    String resposta =
        "Com base nos trechos recuperados da sua base (modo local), o ponto mais relevante encontrado é: "
            + truncar(principal.conteudo(), 320);
    return new RespostaFundamentada(resposta, citacoes, true);
  }

  private String truncar(String texto, int max) {
    String limpo = texto.replace('\n', ' ').trim();
    return limpo.length() > max ? limpo.substring(0, max) + "..." : limpo;
  }
}
