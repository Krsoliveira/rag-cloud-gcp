package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import java.util.List;
import java.util.UUID;

public interface GeradorRespostaPort {

  record CitacaoGerada(UUID chunkId, String trecho) {}

  record RespostaFundamentada(
      String resposta, List<CitacaoGerada> citacoes, boolean evidenciaSuficiente) {}

  RespostaFundamentada gerarResposta(String pergunta, List<ResultadoBuscaChunk> contexto);
}
