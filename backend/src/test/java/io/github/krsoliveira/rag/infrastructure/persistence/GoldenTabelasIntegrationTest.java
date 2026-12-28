package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.application.service.ChatRagService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
class GoldenTabelasIntegrationTest extends AbstractPgVectorIntegrationTest {
  @TempDir static Path armazenamento;
  @Autowired private IngestaoDocumentoService ingestao;
  @Autowired private ChatRagService chat;
  @Autowired private JdbcTemplate jdbc;

  @DynamicPropertySource
  static void configurar(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", () -> armazenamento.toString());
  }

  @Test
  void avaliaRespostasNumericasECitacoesDoConjuntoVersionado() throws IOException {
    String json;
    try (var entrada = getClass().getResourceAsStream("/golden/tabelas.json")) {
      assertThat(entrada).isNotNull();
      json = new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
    }
    var conjunto = JsonMapper.builder().build().readTree(json);
    UUID usuario = UuidV7.gerar();
    jdbc.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, 'Eval', 'hash')",
        usuario,
        "tabelas-" + usuario + "@exemplo.test");
    var documentos = new HashMap<String, UUID>();
    for (var doc : conjunto.path("documentos")) {
      String id = doc.path("id").asString();
      var salvo =
          ingestao.registrarUpload(
              usuario,
              id + ".md",
              "text/markdown",
              "tabelas",
              doc.path("texto").asString().getBytes(StandardCharsets.UTF_8));
      documentos.put(id, salvo.id());
    }
    int casos = 0;
    for (var caso : conjunto.path("casos")) {
      var resposta = chat.responder(usuario, null, caso.path("pergunta").asString(), null, 5);
      assertThat(resposta.evidenciaSuficiente()).as("evidência do caso %s", casos).isTrue();
      assertThat(resposta.resposta())
          .as("resultado do caso %s", casos)
          .contains(caso.path("esperado").asString());
      assertThat(resposta.citacoes())
          .as("citações do caso %s", casos)
          .isNotEmpty()
          .allMatch(c -> c.documentoId().equals(documentos.get(caso.path("documento").asString())));
      casos++;
    }
    assertThat(casos).isGreaterThanOrEqualTo(3);
  }
}
