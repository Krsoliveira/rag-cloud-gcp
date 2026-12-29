package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort.TipoTarefaEmbedding;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** Compara consultas reais no mesmo índice local, sem chamadas a provedores externos. */
@SpringBootTest
class ComparacaoBuscasIntegrationTest extends AbstractPgVectorIntegrationTest {
  @TempDir static Path storage;

  @DynamicPropertySource
  static void configurarIngestao(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", storage::toString);
  }

  @Autowired private IngestaoDocumentoService ingestao;
  @Autowired private ConsultaHibridaService hibrida;
  @Autowired private EmbeddingPort embeddings;
  @Autowired private JdbcTemplate jdbc;

  record DocumentoTeste(String chave, String texto, List<String> perguntas) {}

  record Medicao(List<String> documentos, double ms) {}

  @Test
  void compararEExportar() throws Exception {
    assertThat(System.getProperty("app.cloud.provider", "local")).isEqualTo("local");
    UUID usuario = UuidV7.gerar();
    jdbc.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, 'Benchmark', 'hash')",
        usuario,
        "benchmark-" + usuario + "@exemplo.test");
    var corpus =
        List.of(
            new DocumentoTeste(
                "cloud-run",
                "Cloud Run usa Application Default Credentials para acessar APIs Google. Configure a identidade do serviço e os health checks de readiness.",
                List.of(
                    "Cloud Run Application Default Credentials",
                    "Como configurar a identidade do serviço Cloud Run?",
                    "Como verificar readiness do serviço?")),
            new DocumentoTeste(
                "pgvector",
                "O índice HNSW do pgvector usa distância cosseno. A busca híbrida combina tsvector e vetores com Reciprocal Rank Fusion.",
                List.of(
                    "HNSW pgvector distância cosseno",
                    "Como combinar tsvector e vetores?",
                    "O que é Reciprocal Rank Fusion?")),
            new DocumentoTeste(
                "fila",
                "Cloud Tasks entrega tarefas HTTP com token OIDC. A audiência é a URL base do serviço e a identidade precisa de permissão de invocação.",
                List.of(
                    "Cloud Tasks token OIDC",
                    "Qual audiência usar na entrega da tarefa?",
                    "Qual permissão permite invocar o worker?")),
            new DocumentoTeste(
                "tabela",
                "A receita fictícia foi 100000 em 2024 e 150000 em 2025. A calculadora de tabelas calcula crescimento percentual entre linhas.",
                List.of(
                    "receita 2024 2025 150000",
                    "Como calcular crescimento percentual entre linhas?",
                    "Qual receita de 2024?")),
            new DocumentoTeste(
                "viagem",
                "Em El Calafate o roteiro inclui o glaciar Perito Moreno e trekking no gelo. Em El Chalten a trilha passa pela Laguna de los Tres.",
                List.of(
                    "glaciar Perito Moreno trekking",
                    "Qual trilha passa pela Laguna de los Tres?",
                    "O que visitar em El Calafate?")),
            new DocumentoTeste(
                "segredos",
                "O Secret Manager armazena segredos de aplicação. Conceda secretAccessor apenas à conta de serviço que precisa ler a versão.",
                List.of(
                    "Secret Manager secretAccessor",
                    "Onde armazenar segredos de aplicação?",
                    "Quem pode ler a versão do segredo?")),
            new DocumentoTeste(
                "pdf",
                "O PDFBox extrai texto de PDFs com camada textual. O Layout Parser do Document AI preserva tabelas e cabeçalhos.",
                List.of(
                    "PDFBox camada textual",
                    "Qual serviço preserva tabelas e cabeçalhos?",
                    "Como extrair texto de um PDF pesquisável?")),
            new DocumentoTeste(
                "seguranca",
                "O JWT identifica o usuário da aplicação. O isolamento por usuario_id restringe a busca aos documentos da própria conta.",
                List.of(
                    "JWT usuario_id isolamento",
                    "Como restringir a busca à própria conta?",
                    "O que identifica o usuário da aplicação?")));
    Map<UUID, String> chaves = new HashMap<>();
    for (var doc : corpus) {
      var criado =
          ingestao.registrarUpload(
              usuario,
              doc.chave() + ".md",
              "text/markdown",
              "benchmark",
              ("# " + doc.chave() + "\n" + doc.texto()).getBytes(StandardCharsets.UTF_8));
      chaves.put(criado.id(), doc.chave());
    }
    var linhas = new ArrayList<String>();
    var json = JsonMapper.builder().build();
    for (var doc : corpus) {
      for (String pergunta : doc.perguntas()) {
        // Uma rodada de aquecimento por pergunta precede as três medições.
        lexical(usuario, pergunta);
        vetorial(usuario, pergunta);
        hibrida.buscar(usuario, pergunta, null, 5);
        Map<String, List<Medicao>> medidas = new java.util.LinkedHashMap<>();
        medidas.put("lexical", new ArrayList<>());
        medidas.put("vetorial", new ArrayList<>());
        medidas.put("hibrida", new ArrayList<>());
        for (int i = 0; i < 3; i++) {
          medidas.get("lexical").add(medir(() -> lexical(usuario, pergunta), chaves));
          medidas.get("vetorial").add(medir(() -> vetorial(usuario, pergunta), chaves));
          medidas
              .get("hibrida")
              .add(
                  medir(
                      () ->
                          hibrida.buscar(usuario, pergunta, null, 5).stream()
                              .map(r -> r.documentoId())
                              .toList(),
                      chaves));
        }
        linhas.add(
            json.writeValueAsString(
                Map.of(
                    "pergunta", pergunta, "relevantes", List.of(doc.chave()), "medidas", medidas)));
      }
    }
    Files.createDirectories(Path.of("target"));
    Files.writeString(
        Path.of("target", "comparacao-buscas.jsonl"),
        String.join("\n", linhas) + "\n",
        StandardCharsets.UTF_8);
    assertThat(linhas).hasSize(24);
  }

  private List<UUID> lexical(UUID usuario, String pergunta) {
    return jdbc.query(
        """
        SELECT documento_id FROM documento_chunks
        WHERE usuario_id = ? AND embedding_model_version = ?
          AND busca_texto @@ websearch_to_tsquery('portuguese', ?)
        ORDER BY ts_rank_cd(busca_texto, websearch_to_tsquery('portuguese', ?)) DESC, id
        LIMIT 5
        """,
        (rs, n) -> rs.getObject(1, UUID.class),
        usuario,
        embeddings.versaoModelo(),
        pergunta,
        pergunta);
  }

  private List<UUID> vetorial(UUID usuario, String pergunta) {
    float[] vetor =
        embeddings
            .gerarEmbeddings(List.of(pergunta), TipoTarefaEmbedding.RETRIEVAL_QUERY)
            .getFirst();
    return jdbc.query(
        """
        SELECT documento_id FROM documento_chunks
        WHERE usuario_id = ? AND embedding_model_version = ?
        ORDER BY embedding <=> CAST(? AS vector), id LIMIT 5
        """,
        (rs, n) -> rs.getObject(1, UUID.class),
        usuario,
        embeddings.versaoModelo(),
        PgVectorStoreAdapter.formatarVetor(vetor));
  }

  private Medicao medir(Supplier<List<UUID>> consulta, Map<UUID, String> chaves) {
    long inicio = System.nanoTime();
    List<UUID> ids = consulta.get();
    double ms = (System.nanoTime() - inicio) / 1_000_000.0;
    List<String> documentos = ids.stream().map(chaves::get).toList();
    assertThat(documentos).doesNotContainNull();
    return new Medicao(documentos, ms);
  }
}
