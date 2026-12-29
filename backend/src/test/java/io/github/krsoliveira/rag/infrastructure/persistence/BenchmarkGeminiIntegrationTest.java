package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.application.service.ChatRagService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import io.github.krsoliveira.rag.infrastructure.config.RagProperties;
import io.github.krsoliveira.rag.infrastructure.gcp.GcpCredentialsProvider;
import io.github.krsoliveira.rag.infrastructure.gcp.GcpVertexEmbeddingAdapter;
import io.github.krsoliveira.rag.infrastructure.gcp.GcpVertexGeminiAdapter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Benchmark opcional. A CI normal nunca habilita chamadas ao Vertex. */
@SpringBootTest
@EnabledIfSystemProperty(named = "benchmark.gemini", matches = "true")
class BenchmarkGeminiIntegrationTest extends AbstractPgVectorIntegrationTest {
  @TempDir static Path armazenamento;

  @DynamicPropertySource
  static void configurar(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", armazenamento::toString);
    registry.add("app.gcp.project-id", () -> System.getProperty("benchmark.gemini.project", ""));
    registry.add("app.gcp.location", () -> "us-central1");
    registry.add("app.gcp.gemini-location", () -> "us");
    registry.add("app.gcp.gemini-model", () -> "gemini-3.5-flash");
    registry.add("app.gcp.embedding-model", () -> "gemini-embedding-001");
    registry.add("app.gcp.credentials-path", () -> "");
    registry.add("app.rag.embedding-dimension", () -> "768");
    registry.add("app.rag.embedding-model-version", () -> "gemini-embedding-001:768");
  }

  @TestConfiguration
  static class VertexOptIn {
    @Bean
    Limites limites() {
      return new Limites();
    }

    @Bean
    GcpCredentialsProvider credenciais(GcpProperties props) {
      return new GcpCredentialsProvider(props) {
        @Override
        public com.google.auth.oauth2.GoogleCredentials carregarCredenciais() {
          return super.carregarCredenciais()
              .createWithQuotaProject(System.getProperty("benchmark.gemini.project"));
        }
      };
    }

    @Bean
    @Primary
    EmbeddingPort embeddings(VertexConfig config) {
      return config.embeddings();
    }

    @Bean
    VertexConfig vertex(
        GcpProperties props,
        RagProperties rag,
        GcpCredentialsProvider creds,
        ObjectMapper json,
        Limites limites) {
      return new VertexConfig(new GcpVertexEmbeddingAdapter(props, rag, creds, json), limites);
    }

    @Bean
    @Primary
    Geracao geracao(
        GcpProperties props, GcpCredentialsProvider creds, ObjectMapper json, Limites limites) {
      return new Geracao(new GcpVertexGeminiAdapter(props, creds, json), limites);
    }
  }

  record VertexConfig(GcpVertexEmbeddingAdapter adapter, Limites limites) {
    EmbeddingPort embeddings() {
      return new EmbeddingPort() {
        public List<float[]> gerarEmbeddings(List<String> textos, TipoTarefaEmbedding tipo) {
          return textos.stream()
              .map(texto -> {
                limites.reservar(3 * (bytes(texto) + 16) * 0.15 / 1_000_000);
                limites.bytesEmbedding += bytes(texto) + 16;
                return adapter.gerarEmbeddings(List.of(texto), tipo).getFirst();
              })
              .toList();
        }

        public String versaoModelo() {
          return adapter.versaoModelo();
        }

        public int dimensao() {
          return adapter.dimensao();
        }
      };
    }
  }

  static class Limites {
    final long inicio = System.nanoTime();
    double reservado = 0.05;
    long bytesEmbedding;

    Limites() {
      String projeto = System.getProperty("benchmark.gemini.project", "");
      if (!projeto.matches("[a-z][a-z0-9-]{4,28}[a-z0-9]")
          || !projeto.equals(System.getProperty("benchmark.gemini.authorizedProject"))
          || !"2".equals(System.getProperty("benchmark.gemini.budget"))
          || !"us".equals(System.getProperty("benchmark.gemini.authorizedLocation"))
          || !Boolean.getBoolean("benchmark.gemini.authorized")) {
        throw new IllegalStateException("Informe projeto, orçamento 2 e autorização explícita.");
      }
    }

    void reservar(double valor) {
      if (System.nanoTime() - inicio > TimeUnit.MINUTES.toNanos(100) || reservado + valor > 1.75) {
        throw new IllegalStateException("Limite operacional do benchmark atingido.");
      }
      reservado += valor;
    }
  }

  static class Geracao implements GeradorRespostaPort {
    final GcpVertexGeminiAdapter adapter;
    final Limites limites;
    long entrada;
    long saida;

    Geracao(GcpVertexGeminiAdapter adapter, Limites limites) {
      this.adapter = adapter;
      this.limites = limites;
    }

    public RespostaFundamentada gerarResposta(String pergunta, List<ResultadoBuscaChunk> contexto) {
      long tamanho = bytes(pergunta) + 4096L;
      for (var chunk : contexto) {
        tamanho += bytes(chunk.conteudo()) + 256L;
      }
      if (tamanho > 16000) {
        throw new IllegalStateException("Contexto acima do limite do benchmark.");
      }
      // Preço não global, três tentativas e limite de 1536 tokens de saída e raciocínio.
      limites.reservar(3 * (tamanho * 1.65 + 1536 * 9.90) / 1_000_000);
      var resultado = adapter.gerarRespostaComUso(pergunta, contexto);
      entrada = resultado.tokensEntrada();
      saida = resultado.tokensSaidaERaciocinio();
      return resultado.resposta();
    }
  }

  static int bytes(String texto) {
    return texto.getBytes(StandardCharsets.UTF_8).length;
  }

  record Caso(String pergunta, String documento, List<String> fatos) {}

  record Linha(
      String pergunta,
      int repeticao,
      boolean deveriaResponder,
      boolean respondeu,
      boolean fatosPresentes,
      boolean citacaoCorreta,
      double ms,
      long tokensEntrada,
      long tokensSaidaERaciocinio,
      long bytesEmbedding,
      String resposta,
      List<String> fontes,
      List<String> fatosEsperados) {}

  @Autowired private IngestaoDocumentoService ingestao;
  @Autowired private ChatRagService chat;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Geracao geracao;
  @Autowired private Limites limites;

  @Test
  void medirRespostasReais() throws Exception {
    UUID usuario = UuidV7.gerar();
    jdbc.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, 'Benchmark', 'hash')",
        usuario,
        "benchmark-" + usuario + "@exemplo.test");
    var docs = new HashMap<String, UUID>();
    var textos =
        List.of(
            List.of(
                "aurora",
                "O projeto Aurora tem orçamento fictício de 120 mil reais e prazo de 18 meses."),
            List.of(
                "lago",
                "O laboratório Lago abre às 8 horas e fecha às 17 horas de segunda a sexta."),
            List.of(
                "cedro",
                "O plano Cedro mantém cópias diárias por 30 dias na região fictícia Vale."),
            List.of(
                "neve", "O produto Neve tem garantia fictícia de 24 meses e suporte por chamado."));
    for (var doc : textos) {
      var salvo =
          ingestao.registrarUpload(
              usuario,
              doc.getFirst() + ".md",
              "text/markdown",
              "benchmark",
              ("# " + doc.getFirst() + "\n" + doc.get(1)).getBytes(StandardCharsets.UTF_8));
      docs.put(doc.getFirst(), salvo.id());
    }
    var casos =
        List.of(
            new Caso("Qual é o orçamento do projeto Aurora?", "aurora", List.of("120 mil")),
            new Caso("Qual é o prazo do projeto Aurora?", "aurora", List.of("18 meses")),
            new Caso(
                "Quando o laboratório Lago abre e fecha?", "lago", List.of("8 horas", "17 horas")),
            new Caso("Em quais dias o laboratório Lago abre?", "lago", List.of("segunda", "sexta")),
            new Caso("Por quanto tempo o plano Cedro mantém cópias?", "cedro", List.of("30 dias")),
            new Caso("Com que frequência o plano Cedro faz cópias?", "cedro", List.of("diárias")),
            new Caso("Qual é a garantia do produto Neve?", "neve", List.of("24 meses")),
            new Caso("Como é oferecido o suporte do produto Neve?", "neve", List.of("chamado")),
            new Caso("Qual é o preço do produto Neve?", null, List.of()),
            new Caso("Qual é o endereço do laboratório Lago?", null, List.of()));
    Path saida = Path.of("target", "benchmark-gemini.jsonl");
    Files.createDirectories(saida.getParent());
    Files.writeString(saida, "", StandardCharsets.UTF_8);
    var json = JsonMapper.builder().build();
    for (int repeticao = 1; repeticao <= 2; repeticao++) {
      for (var caso : casos) {
        geracao.entrada = 0;
        geracao.saida = 0;
        long antes = limites.bytesEmbedding;
        long inicio = System.nanoTime();
        var resposta = chat.responder(usuario, null, caso.pergunta(), null, 5);
        double ms = (System.nanoTime() - inicio) / 1_000_000.0;
        String texto = normalizar(resposta.resposta());
        boolean fatos =
            !caso.fatos().isEmpty()
                && caso.fatos().stream().allMatch(f -> texto.contains(normalizar(f)));
        boolean citacao =
            caso.documento() != null
                && !resposta.citacoes().isEmpty()
                && resposta.citacoes().stream()
                    .allMatch(c -> c.documentoId().equals(docs.get(caso.documento())));
        var linha =
            new Linha(
                caso.pergunta(),
                repeticao,
                caso.documento() != null,
                resposta.evidenciaSuficiente(),
                fatos,
                citacao,
                ms,
                geracao.entrada,
                geracao.saida,
                limites.bytesEmbedding - antes,
                resposta.resposta(),
                resposta.citacoes().stream()
                    .map(c ->
                        docs.entrySet().stream()
                            .filter(e -> e.getValue().equals(c.documentoId()))
                            .map(e -> e.getKey())
                            .findFirst()
                            .orElse("desconhecida"))
                    .toList(),
                caso.fatos());
        Files.writeString(
            saida,
            json.writeValueAsString(linha) + "\n",
            StandardCharsets.UTF_8,
            StandardOpenOption.APPEND);
      }
    }
    assertThat(Files.readAllLines(saida)).hasSize(20);
    System.out.printf(Locale.ROOT, "Reserva conservadora máxima USD %.6f%n", limites.reservado);
  }

  static String normalizar(String texto) {
    return Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "")
        .replaceAll("\\s+", " ")
        .trim();
  }
}
