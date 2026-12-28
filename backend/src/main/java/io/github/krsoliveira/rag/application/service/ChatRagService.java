package io.github.krsoliveira.rag.application.service;

import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.Conversa;
import io.github.krsoliveira.rag.domain.model.MensagemConversa;
import io.github.krsoliveira.rag.domain.model.MensagemConversa.CitacaoPersistida;
import io.github.krsoliveira.rag.domain.model.MensagemConversa.PapelMensagem;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.ConversaRepositoryPort;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort.CitacaoGerada;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort.RespostaFundamentada;
import io.github.krsoliveira.rag.domain.service.CalculadoraTabela;
import io.github.krsoliveira.rag.domain.service.TextoEntrada;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ChatRagService {

  public static final String MSG_SEM_EVIDENCIA =
      "Não encontrei evidências suficientes nos seus documentos para responder com segurança.";
  private static final int MAX_TITULO = 120;
  private static final int LIMITE_MENSAGENS = 100;
  private static final int TAMANHO_PAGINA_MAXIMO = 50;

  private final ConversaRepositoryPort conversaRepository;
  private final ConsultaHibridaService consultaHibridaService;
  private final GeradorRespostaPort geradorRespostaPort;
  private final double minVectorScore;
  private final Clock clock;

  public record RespostaChat(
      UUID conversaId,
      String resposta,
      boolean evidenciaSuficiente,
      List<CitacaoPersistida> citacoes) {}

  public ChatRagService(
      ConversaRepositoryPort conversaRepository,
      ConsultaHibridaService consultaHibridaService,
      GeradorRespostaPort geradorRespostaPort,
      double minVectorScore,
      Clock clock) {
    this.conversaRepository = conversaRepository;
    this.consultaHibridaService = consultaHibridaService;
    this.geradorRespostaPort = geradorRespostaPort;
    this.minVectorScore = minVectorScore;
    this.clock = clock;
  }

  public RespostaChat responder(
      UUID usuarioId, UUID conversaIdOpcional, String pergunta, String categoria, Integer topK) {
    if (usuarioId == null) {
      throw new ValidacaoDominioException("usuario_id_obrigatorio", "ID do usuário é obrigatório.");
    }
    if (pergunta == null || pergunta.isBlank()) {
      throw new ValidacaoDominioException("pergunta_vazia", "A pergunta não pode estar vazia.");
    }

    TextoEntrada.validar(pergunta);
    TextoEntrada.validar(categoria);

    String perguntaLimpa = pergunta.trim();
    Instant agora = clock.instant();
    Conversa conversa =
        resolverOuCriarConversa(usuarioId, conversaIdOpcional, perguntaLimpa, agora);

    conversaRepository.salvarMensagem(
        new MensagemConversa(
            UuidV7.gerar(),
            conversa.id(),
            usuarioId,
            PapelMensagem.USUARIO,
            perguntaLimpa,
            List.of(),
            agora));

    List<ResultadoBuscaChunk> chunks =
        consultaHibridaService.buscar(usuarioId, perguntaLimpa, categoria, topK);

    RespostaChat respostaFinal;
    if (!possuiEvidenciaMinima(chunks)) {
      respostaFinal = new RespostaChat(conversa.id(), MSG_SEM_EVIDENCIA, false, List.of());
    } else if (CalculadoraTabela.reconhece(perguntaLimpa)) {
      var calculo = CalculadoraTabela.calcular(perguntaLimpa, chunks);
      respostaFinal =
          calculo
              .map(c -> new RespostaChat(conversa.id(), c.resposta(), true, List.of(c.citacao())))
              .orElseGet(() ->
                  new RespostaChat(
                      conversa.id(),
                      "Não encontrei uma tabela única com as duas linhas e a coluna solicitadas. "
                          + "Informe os nomes exatos ou restrinja a categoria.",
                      false,
                      List.of()));
    } else {
      RespostaFundamentada gerada = geradorRespostaPort.gerarResposta(perguntaLimpa, chunks);
      List<CitacaoPersistida> citacoesValidadas =
          validarCitacoesContraContexto(gerada.citacoes(), chunks);
      boolean suficiente = gerada.evidenciaSuficiente() && !citacoesValidadas.isEmpty();
      String texto =
          !suficiente || gerada.resposta() == null || gerada.resposta().isBlank()
              ? MSG_SEM_EVIDENCIA
              : gerada.resposta().trim();
      respostaFinal = new RespostaChat(conversa.id(), texto, suficiente, citacoesValidadas);
    }

    conversaRepository.salvarMensagem(
        new MensagemConversa(
            UuidV7.gerar(),
            conversa.id(),
            usuarioId,
            PapelMensagem.ASSISTENTE,
            respostaFinal.resposta(),
            respostaFinal.citacoes(),
            clock.instant()));

    return respostaFinal;
  }

  public PaginaResultado<Conversa> listarConversas(UUID usuarioId, int pagina, int tamanho) {
    int tamanhoSeguro = tamanho <= 0 ? 20 : Math.min(tamanho, TAMANHO_PAGINA_MAXIMO);
    return conversaRepository.listarPorUsuarioPaginado(
        usuarioId, Math.max(0, pagina), tamanhoSeguro);
  }

  public List<MensagemConversa> listarMensagens(UUID usuarioId, UUID conversaId) {
    conversaRepository
        .buscarPorIdEUsuario(conversaId, usuarioId)
        .orElseThrow(() ->
            new RecursoNaoEncontradoException(
                "conversa_nao_encontrada", "Conversa não encontrada."));
    return conversaRepository.listarMensagensPorConversaEUsuario(
        usuarioId, conversaId, LIMITE_MENSAGENS);
  }

  private Conversa resolverOuCriarConversa(
      UUID usuarioId, UUID conversaIdOpcional, String pergunta, Instant agora) {
    if (conversaIdOpcional != null) {
      return conversaRepository
          .buscarPorIdEUsuario(conversaIdOpcional, usuarioId)
          .orElseThrow(() ->
              new RecursoNaoEncontradoException(
                  "conversa_nao_encontrada", "Conversa não encontrada."));
    }
    String titulo = pergunta.length() > MAX_TITULO ? pergunta.substring(0, MAX_TITULO) : pergunta;
    return conversaRepository.criar(new Conversa(UuidV7.gerar(), usuarioId, titulo, agora, agora));
  }

  private boolean possuiEvidenciaMinima(List<ResultadoBuscaChunk> chunks) {
    if (chunks == null || chunks.isEmpty()) {
      return false;
    }
    return chunks.stream()
        .anyMatch(c -> c.scoreVetorial() >= minVectorScore || c.scoreLexical() > 0.0);
  }

  /** Descarta qualquer chunkId inventado pelo modelo para evitar citações alucinadas. */
  private List<CitacaoPersistida> validarCitacoesContraContexto(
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

  private String truncarTrecho(String texto) {
    return texto.length() > 240 ? texto.substring(0, 240) + "..." : texto;
  }

  private String normalizarEspacos(String texto) {
    return texto.trim().replaceAll("\\s+", " ");
  }

  private boolean trechoPertenceAoConteudo(String conteudo, String trecho) {
    String citado = normalizarEspacos(trecho).replaceFirst("(?:\\.\\.\\.|…)$", "").trim();
    return !citado.isEmpty() && normalizarEspacos(conteudo).contains(citado);
  }
}
