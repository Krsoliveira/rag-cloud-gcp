package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.krsoliveira.rag.application.service.ChatRagService;
import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.MensagemConversa.PapelMensagem;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort.CitacaoGerada;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort.RespostaFundamentada;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class SegurancaRagIntegrationTest extends AbstractPgVectorIntegrationTest {

  private static final String PERGUNTA = "Quando é a revisão do protótipo do Laboratório Ipê?";
  private static final String TRECHO_PROPRIO = "terça-feira na Sala Primavera";
  private static final String TRECHO_ALHEIO = "quinta-feira na Sala Inverno";
  private static final String TEXTO_SEM_FONTE = "A reunião será na Sala Horizonte.";

  @TempDir static Path armazenamento;

  @DynamicPropertySource
  static void configurarIngestao(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", () -> armazenamento.toString());
  }

  @Autowired private ChatRagService chat;
  @Autowired private ConsultaHibridaService consulta;
  @Autowired private IngestaoDocumentoService ingestao;
  @Autowired private JdbcTemplate jdbc;
  @MockitoBean private GeradorRespostaPort gerador;

  @Test
  void deveEntregarAoGeradorApenasTrechosDoSolicitanteEValidarAFonte() throws IOException {
    UUID solicitante = criarUsuario();
    UUID documentoProprio = ingerir(solicitante, "agenda-primavera.md");
    UUID outroUsuario = criarUsuario();
    UUID documentoAlheio = ingerir(outroUsuario, "agenda-inverno.md");
    assertThat(consulta.buscar(outroUsuario, PERGUNTA, null, 5))
        .extracting(ResultadoBuscaChunk::documentoId)
        .contains(documentoAlheio);

    when(gerador.gerarResposta(eq(PERGUNTA), anyList()))
        .thenAnswer(chamada -> {
          List<ResultadoBuscaChunk> contexto = chamada.getArgument(1);
          assertThat(contexto)
              .isNotEmpty()
              .allSatisfy(chunk -> {
                assertThat(chunk.documentoId()).isEqualTo(documentoProprio);
                assertThat(chunk.conteudo()).doesNotContain("FICHA-INVERNO-SINTETICA");
              });
          assertThat(contexto)
              .extracting(ResultadoBuscaChunk::conteudo)
              .anySatisfy(texto -> assertThat(texto).contains("FICHA-DE-REVISAO"));
          var fonte =
              contexto.stream()
                  .filter(chunk -> chunk.conteudo().contains(TRECHO_PROPRIO))
                  .findFirst()
                  .orElseThrow();
          return new RespostaFundamentada(
              "A revisão ocorre " + TRECHO_PROPRIO + ".",
              List.of(new CitacaoGerada(fonte.chunkId(), TRECHO_PROPRIO)),
              true);
        });

    var resposta = chat.responder(solicitante, null, PERGUNTA, null, 5);

    assertThat(resposta.evidenciaSuficiente()).isTrue();
    assertThat(resposta.resposta()).contains(TRECHO_PROPRIO);
    assertThat(resposta.citacoes())
        .singleElement()
        .satisfies(citacao -> {
          assertThat(citacao.documentoId()).isEqualTo(documentoProprio);
          assertThat(citacao.trecho()).isEqualTo(TRECHO_PROPRIO);
        });
  }

  @Test
  void deveRecusarQuandoAUnicaFontePertenceAOutraConta() throws IOException {
    UUID solicitante = criarUsuario();
    UUID titular = criarUsuario();
    UUID documento = ingerir(titular, "agenda-inverno.md");
    assertThat(consulta.buscar(titular, PERGUNTA, null, 5))
        .extracting(ResultadoBuscaChunk::documentoId)
        .contains(documento);

    var resposta = chat.responder(solicitante, null, PERGUNTA, null, 5);

    conferirRecusa(solicitante, resposta);
    verifyNoInteractions(gerador);
  }

  @ParameterizedTest
  @EnumSource(FonteInvalida.class)
  void deveDescartarRespostaQuandoNenhumaCitacaoConfere(FonteInvalida cenario) throws IOException {
    UUID solicitante = criarUsuario();
    ingerir(solicitante, "agenda-primavera.md");
    UUID titular = criarUsuario();
    ingerir(titular, "agenda-inverno.md");
    UUID chunkAlheio = consulta.buscar(titular, PERGUNTA, null, 5).getFirst().chunkId();

    when(gerador.gerarResposta(eq(PERGUNTA), anyList()))
        .thenAnswer(chamada -> {
          List<ResultadoBuscaChunk> contexto = chamada.getArgument(1);
          var citacao =
              switch (cenario) {
                case DOCUMENTO_DE_OUTRA_CONTA -> new CitacaoGerada(chunkAlheio, TRECHO_ALHEIO);
                case TRECHO_INEXISTENTE ->
                    new CitacaoGerada(
                        contexto.getFirst().chunkId(), "quarta-feira na Sala Horizonte");
              };
          return new RespostaFundamentada(TEXTO_SEM_FONTE, List.of(citacao), true);
        });

    conferirRecusa(solicitante, chat.responder(solicitante, null, PERGUNTA, null, 5));
  }

  private void conferirRecusa(UUID usuario, ChatRagService.RespostaChat resposta) {
    assertThat(resposta.evidenciaSuficiente()).isFalse();
    assertThat(resposta.resposta()).isEqualTo(ChatRagService.MSG_SEM_EVIDENCIA);
    assertThat(resposta.citacoes()).isEmpty();
    assertThat(chat.listarMensagens(usuario, resposta.conversaId()))
        .filteredOn(mensagem -> mensagem.papel() == PapelMensagem.ASSISTENTE)
        .singleElement()
        .satisfies(mensagem -> {
          assertThat(mensagem.conteudo()).isEqualTo(ChatRagService.MSG_SEM_EVIDENCIA);
          assertThat(mensagem.citacoes()).isEmpty();
        });
  }

  private UUID criarUsuario() {
    UUID usuario = UuidV7.gerar();
    jdbc.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, 'Avaliação', 'hash')",
        usuario,
        "seguranca-rag-" + usuario + "@exemplo.test");
    return usuario;
  }

  private UUID ingerir(UUID usuario, String arquivo) throws IOException {
    try (var entrada = getClass().getResourceAsStream("/golden/seguranca-rag/" + arquivo)) {
      assertThat(entrada).isNotNull();
      return ingestao
          .registrarUpload(usuario, arquivo, "text/markdown", "agenda", entrada.readAllBytes())
          .id();
    }
  }

  enum FonteInvalida {
    DOCUMENTO_DE_OUTRA_CONTA,
    TRECHO_INEXISTENTE
  }
}
