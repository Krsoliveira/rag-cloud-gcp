package io.github.krsoliveira.rag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.model.Conversa;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.FiltroBuscaHibrida;
import io.github.krsoliveira.rag.domain.model.MensagemConversa;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.ConversaRepositoryPort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChatRagServiceTest {

  @Test
  void deveBloquearNoPolicyGateSemAcionarLlmQuandoScoreAbaixoDoLimiar() {
    GeradorFake gerador = new GeradorFake(List.of());
    VectorStoreFake vectorStore =
        new VectorStoreFake(
            List.of(
                new ResultadoBuscaChunk(
                    UuidV7.gerar(),
                    UuidV7.gerar(),
                    "geral",
                    "Seção",
                    1,
                    1,
                    "Irrelevante",
                    0.05,
                    0.0,
                    0.01)));
    ChatRagService service = criarService(vectorStore, gerador);

    var resp = service.responder(UuidV7.gerar(), null, "Pergunta fora da base", null, 5);

    assertThat(resp.evidenciaSuficiente()).isFalse();
    assertThat(resp.citacoes()).isEmpty();
    assertThat(gerador.chamado).isFalse();
  }

  @Test
  void deveDescartarCitacoesComChunkIdInventadoPeloModelo() {
    UUID chunkRealId = UuidV7.gerar();
    UUID chunkInventadoId = UuidV7.gerar();
    VectorStoreFake vectorStore =
        new VectorStoreFake(
            List.of(
                new ResultadoBuscaChunk(
                    chunkRealId,
                    UuidV7.gerar(),
                    "estudos",
                    "Cloud",
                    1,
                    1,
                    "Conteúdo real",
                    0.85,
                    0.5,
                    0.03)));
    GeradorFake gerador =
        new GeradorFake(
            List.of(
                new GeradorRespostaPort.CitacaoGerada(chunkRealId, "real"),
                new GeradorRespostaPort.CitacaoGerada(chunkInventadoId, "alucinada")));
    ChatRagService service = criarService(vectorStore, gerador);

    var resp = service.responder(UuidV7.gerar(), null, "Pergunta válida", null, 5);

    assertThat(resp.evidenciaSuficiente()).isTrue();
    assertThat(resp.citacoes()).hasSize(1);
    assertThat(resp.citacoes().getFirst().chunkId()).isEqualTo(chunkRealId);
  }

  @Test
  void deveDescartarTrechoInventadoMesmoComIdReal() {
    UUID id = UuidV7.gerar();
    var store =
        new VectorStoreFake(
            List.of(
                new ResultadoBuscaChunk(
                    id,
                    UuidV7.gerar(),
                    "geral",
                    null,
                    1,
                    1,
                    "Receita de 100 reais",
                    0.9,
                    0.5,
                    0.03)));
    var gerador =
        new GeradorFake(List.of(new GeradorRespostaPort.CitacaoGerada(id, "Receita de 900 reais")));
    var resposta =
        criarService(store, gerador).responder(UuidV7.gerar(), null, "Receita?", null, 5);
    assertThat(resposta.evidenciaSuficiente()).isFalse();
    assertThat(resposta.citacoes()).isEmpty();
  }

  @Test
  void deveRejeitarAcessoAConversaDeOutroUsuario() {
    ChatRagService service =
        criarService(new VectorStoreFake(List.of()), new GeradorFake(List.of()));

    assertThatThrownBy(() -> service.listarMensagens(UuidV7.gerar(), UuidV7.gerar()))
        .isInstanceOf(RecursoNaoEncontradoException.class);
  }

  private ChatRagService criarService(VectorStorePort vectorStore, GeradorRespostaPort gerador) {
    ConsultaHibridaService consulta =
        new ConsultaHibridaService(new EmbeddingFake(), vectorStore, 5, 20, 60);
    return new ChatRagService(
        new ConversaRepoMemoria(),
        consulta,
        gerador,
        0.20,
        Clock.fixed(Instant.parse("2026-12-20T20:00:00Z"), ZoneOffset.UTC));
  }

  private static final class EmbeddingFake implements EmbeddingPort {
    @Override
    public List<float[]> gerarEmbeddings(List<String> textos, TipoTarefaEmbedding tipoTarefa) {
      return List.of(new float[] {1.0f, 0.0f});
    }

    @Override
    public String versaoModelo() {
      return "fake:2";
    }

    @Override
    public int dimensao() {
      return 2;
    }
  }

  private static final class VectorStoreFake implements VectorStorePort {
    private final List<ResultadoBuscaChunk> retorno;

    private VectorStoreFake(List<ResultadoBuscaChunk> retorno) {
      this.retorno = retorno;
    }

    @Override
    public void substituirChunksDoDocumento(
        UUID usuarioId, UUID documentoId, List<DocumentoChunk> chunks) {}

    @Override
    public List<ResultadoBuscaChunk> buscarHibrido(
        FiltroBuscaHibrida filtro, float[] queryEmbedding) {
      return retorno;
    }
  }

  private static final class GeradorFake implements GeradorRespostaPort {
    private final List<CitacaoGerada> citacoes;
    private boolean chamado;

    private GeradorFake(List<CitacaoGerada> citacoes) {
      this.citacoes = citacoes;
    }

    @Override
    public RespostaFundamentada gerarResposta(String pergunta, List<ResultadoBuscaChunk> contexto) {
      this.chamado = true;
      return new RespostaFundamentada("Resposta gerada.", citacoes, true);
    }
  }

  private static final class ConversaRepoMemoria implements ConversaRepositoryPort {
    private final Map<UUID, Conversa> conversas = new HashMap<>();
    private final List<MensagemConversa> mensagens = new ArrayList<>();

    @Override
    public Conversa criar(Conversa conversa) {
      conversas.put(conversa.id(), conversa);
      return conversa;
    }

    @Override
    public Optional<Conversa> buscarPorIdEUsuario(UUID conversaId, UUID usuarioId) {
      return Optional.ofNullable(conversas.get(conversaId))
          .filter(c -> c.usuarioId().equals(usuarioId));
    }

    @Override
    public PaginaResultado<Conversa> listarPorUsuarioPaginado(
        UUID usuarioId, int pagina, int tamanho) {
      return new PaginaResultado<>(List.of(), pagina, tamanho, 0);
    }

    @Override
    public MensagemConversa salvarMensagem(MensagemConversa mensagem) {
      mensagens.add(mensagem);
      return mensagem;
    }

    @Override
    public List<MensagemConversa> listarMensagensPorConversaEUsuario(
        UUID usuarioId, UUID conversaId, int limite) {
      return mensagens.stream()
          .filter(m -> m.usuarioId().equals(usuarioId) && m.conversaId().equals(conversaId))
          .toList();
    }
  }
}
