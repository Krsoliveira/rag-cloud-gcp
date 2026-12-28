package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.application.service.ChatRagService;
import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.Documento;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

/** Avaliação offline (golden set 100% fictício) medindo Recall@5, MRR@5 e policy gate. */
@SpringBootTest
class GoldenSetRetrievalIntegrationTest extends AbstractPgVectorIntegrationTest {

  @TempDir static java.nio.file.Path tempStorageDir;

  @DynamicPropertySource
  static void configurarIngestao(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", () -> tempStorageDir.toString());
  }

  @Autowired private IngestaoDocumentoService ingestaoService;
  @Autowired private ConsultaHibridaService consultaHibridaService;
  @Autowired private ChatRagService chatRagService;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void deveAtingirRecall5EMrr5EAcionarPolicyGateForaDaBase() throws Exception {
    UUID usuarioId = UuidV7.gerar();
    jdbcTemplate.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, 'Eval', 'hash')",
        usuarioId,
        "eval-" + usuarioId + "@exemplo.test");

    Documento docCloud =
        ingestaoService.registrarUpload(
            usuarioId,
            "guia-cloud-run.md",
            "text/markdown",
            "cloud",
            """
            # Deploy Cloud Run
            Use Workload Identity Federation e Application Default Credentials em staging e producao.
            Configure health checks liveness e readiness em /health sem expor detalhes internos.
            """
                .getBytes(StandardCharsets.UTF_8));

    Documento docPgvector =
        ingestaoService.registrarUpload(
            usuarioId,
            "manual-pgvector.md",
            "text/markdown",
            "banco",
            """
            # Indices HNSW no pgvector
            O indice HNSW usa vector_cosine_ops com operador de distancia cosseno <=>.
            Combine vetorial com busca lexical tsvector em portugues usando Reciprocal Rank Fusion RRF.
            """
                .getBytes(StandardCharsets.UTF_8));

    Documento docViagem =
        ingestaoService.registrarUpload(
            usuarioId,
            "roteiro-patagonia.md",
            "text/markdown",
            "viagem",
            """
            # Roteiro Patagonia
            Em El Calafate visite o glaciar Perito Moreno pela manha e reserve o trekking no gelo.
            Em El Chalten faca a trilha Laguna de los Tres com casaco impermeavel corta-vento.
            """
                .getBytes(StandardCharsets.UTF_8));

    record CasoEval(String pergunta, UUID documentoEsperado) {}
    List<CasoEval> casos =
        List.of(
            new CasoEval("Workload Identity Federation Cloud Run", docCloud.id()),
            new CasoEval("health checks liveness readiness", docCloud.id()),
            new CasoEval("HNSW vector_cosine_ops cosseno", docPgvector.id()),
            new CasoEval("Reciprocal Rank Fusion tsvector portugues", docPgvector.id()),
            new CasoEval("glaciar Perito Moreno trekking", docViagem.id()),
            new CasoEval("trilha Laguna de los Tres El Chalten", docViagem.id()));

    var linhas = new ArrayList<String>();
    var json = JsonMapper.builder().build();
    int hits = 0;
    double somaMrr = 0.0;
    for (CasoEval caso : casos) {
      List<ResultadoBuscaChunk> res =
          consultaHibridaService.buscar(usuarioId, caso.pergunta(), null, 5);
      linhas.add(
          json.writeValueAsString(
              Map.of(
                  "pergunta", caso.pergunta(),
                  "relevantes", List.of(caso.documentoEsperado().toString()),
                  "candidatos",
                      res.stream()
                          .map(c -> Map.of("id", c.documentoId().toString(), "texto", c.conteudo()))
                          .toList())));
      int rankEncontrado = -1;
      for (int i = 0; i < res.size(); i++) {
        if (res.get(i).documentoId().equals(caso.documentoEsperado())) {
          rankEncontrado = i + 1;
          break;
        }
      }
      if (rankEncontrado > 0) {
        hits++;
        somaMrr += 1.0 / rankEncontrado;
      }
    }

    Files.createDirectories(Path.of("target"));
    Files.writeString(
        Path.of("target", "rag-candidatos.jsonl"),
        String.join("\n", linhas) + "\n",
        StandardCharsets.UTF_8);

    double recallAt5 = hits / (double) casos.size();
    double mrrAt5 = somaMrr / casos.size();

    assertThat(recallAt5).as("Recall@5").isGreaterThanOrEqualTo(0.80);
    assertThat(mrrAt5).as("MRR@5").isGreaterThanOrEqualTo(0.70);

    // Pergunta completamente fora da base -> policy gate recusa sem citações.
    var foraDaBase =
        chatRagService.responder(
            usuarioId, null, "xyzzyqux astronauta submarino jurassico", null, 5);
    assertThat(foraDaBase.evidenciaSuficiente()).isFalse();
    assertThat(foraDaBase.citacoes()).isEmpty();
  }
}
