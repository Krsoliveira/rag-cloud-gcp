package io.github.krsoliveira.rag.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.infrastructure.observability.CorrelationIdFilter;
import io.github.krsoliveira.rag.infrastructure.persistence.AbstractPgVectorIntegrationTest;
import jakarta.servlet.Filter;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class PipelineIngestaoEChatIntegrationTest extends AbstractPgVectorIntegrationTest {

  private static final Pattern TOKEN_PATTERN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");
  private static final Pattern ID_PATTERN = Pattern.compile("\"id\":\"([^\"]+)\"");
  private static final Pattern CONVERSA_ID_PATTERN = Pattern.compile("\"conversaId\":\"([^\"]+)\"");

  @TempDir static java.nio.file.Path tempStorageDir;

  @DynamicPropertySource
  static void configurarIngestao(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", () -> tempStorageDir.toString());
  }

  @Autowired private WebApplicationContext context;
  @Autowired private CorrelationIdFilter correlationIdFilter;

  @Autowired
  @Qualifier("springSecurityFilterChain")
  private Filter springSecurityFilterChain;

  @Autowired private JdbcTemplate jdbcTemplate;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    this.mockMvc =
        MockMvcBuilders.webAppContextSetup(context)
            .addFilters(correlationIdFilter, springSecurityFilterChain)
            .build();
  }

  @Test
  void deveExecutarPipelineCompletoUploadPdfChunksChatEBola() throws Exception {
    String tokenA = registrarUsuario("alice-pipe-" + UuidV7.gerar() + "@exemplo.test");
    String tokenB = registrarUsuario("bruno-pipe-" + UuidV7.gerar() + "@exemplo.test");

    byte[] pdfBytes =
        gerarPdfSimples(
            "Guia de Cloud Run e Workload Identity Federation. "
                + "Em producao nunca use chaves JSON estaticas para autenticar servicos GCP. "
                + "Sempre configure menor privilegio IAM e timeouts explicitos.");

    MockMultipartFile arquivoPdf =
        new MockMultipartFile("arquivo", "guia-cloud.pdf", "application/pdf", pdfBytes);

    // 1. Upload PDF real -> 202 e já INDEXADO (sync-local=true)
    MvcResult uploadRes =
        mockMvc
            .perform(
                multipart("/api/v1/documentos")
                    .file(arquivoPdf)
                    .param("categoria", "estudos")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").value("INDEXADO"))
            .andReturn();

    UUID docId = UUID.fromString(extrair(ID_PATTERN, uploadRes.getResponse().getContentAsString()));

    // 2. Upload duplicado -> 409 Conflict
    mockMvc
        .perform(
            multipart("/api/v1/documentos")
                .file(arquivoPdf)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isConflict());

    // 3. Upload PDF falso (magic bytes inválidos) -> 422
    MockMultipartFile falso =
        new MockMultipartFile(
            "arquivo",
            "falso.pdf",
            "application/pdf",
            "isso nao e um pdf".getBytes(StandardCharsets.UTF_8));
    mockMvc
        .perform(
            multipart("/api/v1/documentos")
                .file(falso)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isUnprocessableContent());

    // 4. Inspetor de chunks -> paginaInicio=1, tokenCount > 0, modelo preenchido
    mockMvc
        .perform(
            get("/api/v1/documentos/" + docId + "/chunks")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.itens[0].paginaInicio").value(1))
        .andExpect(jsonPath("$.itens[0].tokenCount").isNumber())
        .andExpect(jsonPath("$.itens[0].embeddingModelVersion").isNotEmpty());

    // 5. Chat fundamentado -> retorna resposta e citação válida
    MvcResult chatRes =
        mockMvc
            .perform(
                post("/api/v1/chat")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"pergunta\":\"Como autenticar Cloud Run sem chaves JSON estaticas?\",\"categoria\":\"estudos\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.evidenciaSuficiente").value(true))
            .andExpect(jsonPath("$.citacoes.length()").value(1))
            .andReturn();

    UUID conversaId =
        UUID.fromString(extrair(CONVERSA_ID_PATTERN, chatRes.getResponse().getContentAsString()));

    mockMvc
        .perform(
            get("/api/v1/conversas/" + conversaId + "/mensagens")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));

    // 6. BOLA: Bruno tenta ler/listar chunks/deletar documento e ler conversa da Alice -> 404
    mockMvc
        .perform(
            get("/api/v1/documentos/" + docId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/documentos/" + docId + "/chunks")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            delete("/api/v1/documentos/" + docId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/conversas/" + conversaId + "/mensagens")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
        .andExpect(status().isNotFound());

    // 7. Alice deleta o próprio documento -> 204 e cascata remove chunks
    mockMvc
        .perform(
            delete("/api/v1/documentos/" + docId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
        .andExpect(status().isNoContent());

    Integer chunksRestantes =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM documento_chunks WHERE documento_id = ?", Integer.class, docId);
    assertThat(chunksRestantes).isZero();
  }

  private String registrarUsuario(String email) throws Exception {
    MvcResult res =
        mockMvc
            .perform(
                post("/api/v1/auth/registrar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"email\":\""
                            + email
                            + "\",\"nome\":\"Usuario\",\"senha\":\"SenhaForte123\"}"))
            .andExpect(status().isCreated())
            .andReturn();
    return extrair(TOKEN_PATTERN, res.getResponse().getContentAsString());
  }

  private byte[] gerarPdfSimples(String texto) throws Exception {
    try (PDDocument doc = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PDPage page = new PDPage();
      doc.addPage(page);
      try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
        cs.newLineAtOffset(50, 700);
        cs.showText(texto);
        cs.endText();
      }
      doc.save(out);
      return out.toByteArray();
    }
  }

  private String extrair(Pattern pattern, String json) {
    Matcher m = pattern.matcher(json);
    assertThat(m.find()).as("Campo não encontrado em: " + json).isTrue();
    return m.group(1);
  }
}
