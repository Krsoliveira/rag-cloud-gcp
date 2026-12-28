package io.github.krsoliveira.rag.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort.TipoTarefaEmbedding;
import io.github.krsoliveira.rag.infrastructure.observability.CorrelationIdFilter;
import io.github.krsoliveira.rag.infrastructure.persistence.AbstractPgVectorIntegrationTest;
import io.github.krsoliveira.rag.infrastructure.persistence.JdbcRefreshTokenRepositoryAdapter;
import io.github.krsoliveira.rag.infrastructure.persistence.PgVectorStoreAdapter;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class AuthEAbusoIntegrationTest extends AbstractPgVectorIntegrationTest {

  private static final Pattern ACCESS_TOKEN_PATTERN =
      Pattern.compile("\"accessToken\":\"([^\"]+)\"");
  private static final Pattern REFRESH_TOKEN_PATTERN =
      Pattern.compile("\"refreshToken\":\"([^\"]+)\"");
  private static final Pattern USER_ID_PATTERN = Pattern.compile("\"id\":\"([^\"]+)\"");

  @Autowired private WebApplicationContext context;
  @Autowired private CorrelationIdFilter correlationIdFilter;

  @Autowired
  @Qualifier("springSecurityFilterChain")
  private Filter springSecurityFilterChain;

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private PgVectorStoreAdapter vectorStore;
  @Autowired private EmbeddingPort embeddingPort;

  @MockitoSpyBean private JdbcRefreshTokenRepositoryAdapter refreshRepository;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    this.mockMvc =
        MockMvcBuilders.webAppContextSetup(context)
            .addFilters(correlationIdFilter, springSecurityFilterChain)
            .build();
  }

  @Test
  void deveBloquearSemTokenComTokenForjadoComTokenExpiradoEVerificarHeaders() throws Exception {
    mockMvc
        .perform(get("/api/v1/usuarios/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(header().exists("Content-Security-Policy"));

    String tokenForjado =
        Jwts.builder()
            .issuer("rag-cloud-gcp")
            .subject(UuidV7.gerar().toString())
            .claim("email", "fake@exemplo.test")
            .claim("typ", "access")
            .issuedAt(Date.from(Instant.now()))
            .expiration(Date.from(Instant.now().plusSeconds(600)))
            .signWith(
                Keys.hmacShaKeyFor(
                    "outra-chave-maliciosa-de-32-caracteres-xyz".getBytes(StandardCharsets.UTF_8)),
                Jwts.SIG.HS256)
            .compact();

    mockMvc
        .perform(
            get("/api/v1/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenForjado))
        .andExpect(status().isUnauthorized());

    String tokenExpirado =
        Jwts.builder()
            .issuer("rag-cloud-gcp")
            .subject(UuidV7.gerar().toString())
            .claim("email", "exp@exemplo.test")
            .claim("typ", "access")
            .issuedAt(Date.from(Instant.now().minusSeconds(3600)))
            .expiration(Date.from(Instant.now().minusSeconds(1800)))
            .signWith(
                Keys.hmacShaKeyFor(
                    "chave-de-teste-jwt-com-pelo-menos-32-caracteres-2026"
                        .getBytes(StandardCharsets.UTF_8)),
                Jwts.SIG.HS256)
            .compact();

    mockMvc
        .perform(
            get("/api/v1/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenExpirado))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void deveRegistrarAutenticarRotacionarRefreshEDerrubarTokenNaTrocaDeSenha() throws Exception {
    String email = "fluxo-" + UuidV7.gerar() + "@exemplo.test";
    String bodyRegistro =
        "{\"email\":\"" + email + "\",\"nome\":\"Alice\",\"senha\":\"SenhaForte123\"}";

    MvcResult reg =
        mockMvc
            .perform(
                post("/api/v1/auth/registrar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(bodyRegistro))
            .andExpect(status().isCreated())
            .andReturn();

    String regJson = reg.getResponse().getContentAsString();
    String accessToken = extrair(ACCESS_TOKEN_PATTERN, regJson);
    String refreshToken = extrair(REFRESH_TOKEN_PATTERN, regJson);
    UUID userId = UUID.fromString(extrair(USER_ID_PATTERN, regJson));

    // Registro duplicado -> 409
    mockMvc
        .perform(
            post("/api/v1/auth/registrar")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyRegistro))
        .andExpect(status().isConflict());

    // Perfil autenticado -> 200
    mockMvc
        .perform(
            get("/api/v1/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(email));

    // Refresh rotacionado -> 200; reuso do antigo -> 401
    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty());

    mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andExpect(status().isUnauthorized());

    // Troca de senha -> 204 e derruba token emitido anteriormente (avança senha_alterada_em +2s
    // para determinismo)
    mockMvc
        .perform(
            post("/api/v1/usuarios/me/senha")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\":\"SenhaForte123\",\"novaSenha\":\"NovaSenhaForte456\"}"))
        .andExpect(status().isNoContent());

    jdbcTemplate.update(
        "UPDATE usuarios SET senha_alterada_em = ? WHERE id = ?",
        Timestamp.from(Instant.now().plusSeconds(2)),
        userId);

    mockMvc
        .perform(
            get("/api/v1/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
        .andExpect(status().isUnauthorized());

    // Desativação imediata: novo login falha com mesma mensagem de senha errada
    jdbcTemplate.update("UPDATE usuarios SET ativo = FALSE WHERE id = ?", userId);
    String bodyCerta = "{\"email\":\"" + email + "\",\"senha\":\"NovaSenhaForte456\"}";
    String bodyErrada = "{\"email\":\"" + email + "\",\"senha\":\"SenhaErrada999\"}";

    MvcResult r1 =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(bodyCerta))
            .andExpect(status().isUnauthorized())
            .andReturn();
    MvcResult r2 =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(bodyErrada))
            .andExpect(status().isUnauthorized())
            .andReturn();

    assertThat(r1.getResponse().getContentAsString()).contains("E-mail ou senha inválidos.");
    assertThat(r2.getResponse().getContentAsString()).contains("E-mail ou senha inválidos.");
  }

  @Test
  void deveIsolarBuscaHibridaEntreUsuariosAutenticadosBola() throws Exception {
    String emailA = "alice-bola-" + UuidV7.gerar() + "@exemplo.test";
    String emailB = "bruno-bola-" + UuidV7.gerar() + "@exemplo.test";

    MvcResult regA =
        mockMvc
            .perform(
                post("/api/v1/auth/registrar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\""
                            + emailA
                            + "\",\"nome\":\"Alice\",\"senha\":\"SenhaForte123\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    MvcResult regB =
        mockMvc
            .perform(
                post("/api/v1/auth/registrar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\""
                            + emailB
                            + "\",\"nome\":\"Bruno\",\"senha\":\"SenhaForte123\"}"))
            .andExpect(status().isCreated())
            .andReturn();

    String jsonA = regA.getResponse().getContentAsString();
    String jsonB = regB.getResponse().getContentAsString();
    UUID idA = UUID.fromString(extrair(USER_ID_PATTERN, jsonA));
    String tokenA = extrair(ACCESS_TOKEN_PATTERN, jsonA);
    String tokenB = extrair(ACCESS_TOKEN_PATTERN, jsonB);

    UUID docA = UuidV7.gerar();
    jdbcTemplate.update(
        """
        INSERT INTO documentos (
            id, usuario_id, nome_original, categoria, tipo_arquivo,
            tamanho_bytes, sha256, storage_uri, status
        ) VALUES (?, ?, 'segredo-alice.md', 'pessoal', 'MD', 512, ?, 'local://a', 'INDEXADO')
        """,
        docA,
        idA,
        sha256(docA.toString()));

    String conteudo = "Código exclusivo de estudo Kubernetes Gateway API.";
    float[] embedding =
        embeddingPort
            .gerarEmbeddings(List.of(conteudo), TipoTarefaEmbedding.RETRIEVAL_DOCUMENT)
            .getFirst();
    DocumentoChunk chunkA =
        new DocumentoChunk(
            UuidV7.gerar(),
            docA,
            idA,
            "pessoal",
            0,
            1,
            1,
            "Rede",
            conteudo,
            sha256(conteudo),
            10,
            embedding,
            embeddingPort.versaoModelo());
    vectorStore.substituirChunksDoDocumento(idA, docA, List.of(chunkA));

    String consultaJson = "{\"pergunta\":\"Kubernetes Gateway API\",\"topK\":5}";

    mockMvc
        .perform(
            post("/api/v1/busca")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(consultaJson))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.resultados.length()").value(1));

    // Bruno tenta buscar o conteúdo da Alice e deve receber lista vazia.
    mockMvc
        .perform(
            post("/api/v1/busca")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(consultaJson))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.resultados.length()").value(0));
  }

  @Test
  void devePersistirUmUnicoSubstitutoParaRenovacoesConcorrentes() throws Exception {
    SessaoTeste sessao = registrarSessao();
    var leiturasConcluidas = new CyclicBarrier(2);
    doAnswer(
            invocation -> {
              var token = invocation.callRealMethod();
              leiturasConcluidas.await(10, TimeUnit.SECONDS);
              return token;
            })
        .when(refreshRepository)
        .buscarPorHash(sha256(sessao.refreshToken()));

    var executor = Executors.newFixedThreadPool(2);
    try {
      var primeira = executor.submit(() -> renovarSessao(sessao.refreshToken()));
      var segunda = executor.submit(() -> renovarSessao(sessao.refreshToken()));
      List<MvcResult> respostas =
          List.of(primeira.get(20, TimeUnit.SECONDS), segunda.get(20, TimeUnit.SECONDS));
      assertThat(respostas)
          .extracting(resposta -> resposta.getResponse().getStatus())
          .containsExactlyInAnyOrder(200, 401);

      var respostaOk =
          respostas.stream()
              .filter(resposta -> resposta.getResponse().getStatus() == 200)
              .findFirst()
              .orElseThrow();
      String substituto =
          extrair(REFRESH_TOKEN_PATTERN, respostaOk.getResponse().getContentAsString());
      assertThat(substituto).isNotEqualTo(sessao.refreshToken());
      assertThat(hashesAtivos(sessao.usuarioId())).containsExactly(sha256(substituto));
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void devePreservarTokenOriginalQuandoGravacaoDoSubstitutoFalha() throws Exception {
    SessaoTeste sessao = registrarSessao();

    // O índice mantém a linha original atualizável e força falha no INSERT do substituto.
    jdbcTemplate.execute(
        "CREATE UNIQUE INDEX teste_renovacao_um_token ON refresh_tokens (usuario_id)"
            + " WHERE usuario_id = '"
            + sessao.usuarioId()
            + "'");
    try {
      assertThat(renovarSessao(sessao.refreshToken()).getResponse().getStatus()).isEqualTo(500);
      assertThat(hashesAtivos(sessao.usuarioId())).containsExactly(sha256(sessao.refreshToken()));
    } finally {
      jdbcTemplate.execute("DROP INDEX teste_renovacao_um_token");
    }

    var novaResposta = renovarSessao(sessao.refreshToken()).getResponse();
    assertThat(novaResposta.getStatus()).isEqualTo(200);
    String substituto = extrair(REFRESH_TOKEN_PATTERN, novaResposta.getContentAsString());
    assertThat(substituto).isNotEqualTo(sessao.refreshToken());
    assertThat(hashesAtivos(sessao.usuarioId())).containsExactly(sha256(substituto));
  }

  @Test
  void deveRejeitarRefreshExpiradoOuRevogadoPeloLogout() throws Exception {
    SessaoTeste expirada = registrarSessao();
    jdbcTemplate.update(
        "UPDATE refresh_tokens SET expira_em = CURRENT_TIMESTAMP - INTERVAL '1 minute'"
            + " WHERE usuario_id = ?",
        expirada.usuarioId());
    assertThat(renovarSessao(expirada.refreshToken()).getResponse().getStatus()).isEqualTo(401);

    SessaoTeste encerrada = registrarSessao();
    mockMvc
        .perform(
            post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + encerrada.refreshToken() + "\"}"))
        .andExpect(status().isNoContent());

    assertThat(renovarSessao(encerrada.refreshToken()).getResponse().getStatus()).isEqualTo(401);
    assertThat(hashesAtivos(encerrada.usuarioId())).isEmpty();
  }

  private List<String> hashesAtivos(UUID usuarioId) {
    return jdbcTemplate.queryForList(
        "SELECT token_hash FROM refresh_tokens WHERE usuario_id = ? AND revogado_em IS NULL"
            + " AND expira_em > CURRENT_TIMESTAMP",
        String.class,
        usuarioId);
  }

  private MvcResult renovarSessao(String refreshToken) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
        .andReturn();
  }

  private SessaoTeste registrarSessao() throws Exception {
    String email = "rotacao-" + UuidV7.gerar() + "@exemplo.test";
    String json =
        mockMvc
            .perform(
                post("/api/v1/auth/registrar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\""
                            + email
                            + "\",\"nome\":\"Teste\",\"senha\":\"SenhaForte123\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return new SessaoTeste(
        UUID.fromString(extrair(USER_ID_PATTERN, json)), extrair(REFRESH_TOKEN_PATTERN, json));
  }

  private record SessaoTeste(UUID usuarioId, String refreshToken) {}

  private String extrair(Pattern pattern, String json) {
    Matcher matcher = pattern.matcher(json);
    assertThat(matcher.find()).as("Campo não encontrado no JSON: " + json).isTrue();
    return matcher.group(1);
  }

  private String sha256(String valor) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
