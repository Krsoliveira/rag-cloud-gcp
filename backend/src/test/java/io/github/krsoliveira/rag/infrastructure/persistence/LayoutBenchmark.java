package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;

import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.BlocoExtraido;
import io.github.krsoliveira.rag.domain.model.TipoArquivo;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.OcrPort;
import io.github.krsoliveira.rag.domain.service.CalculadoraTabela;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import io.github.krsoliveira.rag.infrastructure.extract.ExtratorTextoAdapter;
import io.github.krsoliveira.rag.infrastructure.gcp.GcpCredentialsProvider;
import io.github.krsoliveira.rag.infrastructure.gcp.GcpDocumentAiOcrAdapter;
import io.github.krsoliveira.rag.infrastructure.local.LocalOcrAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Benchmark manual. Exige configuração explícita para chamadas faturáveis. */
@SpringBootTest
@EnabledIfSystemProperty(named = "benchmark.layout", matches = "true")
class LayoutBenchmark extends AbstractPgVectorIntegrationTest {

  private static final int MAX_PAGINAS_FATURAVEIS_POR_RODADA = 9;
  private static final int RODADAS_CLOUD = 3;
  private static final int RODADAS_LOCAIS = 10;
  private static final double USD_POR_PAGINA = 0.01;
  private static final Pattern ID = Pattern.compile("[a-z0-9-]+");
  private static final Pattern DIVISAO_CELULAS = Pattern.compile("(?<!\\\\)\\|");
  private static final Pattern SEPARADOR = Pattern.compile(":?-{3,}:?");
  private static final Path SAIDA = Path.of("target", "layout-resultados.jsonl");

  @TempDir static Path armazenamento;

  @DynamicPropertySource
  static void configurar(DynamicPropertyRegistry registry) {
    registry.add("app.ingest.sync-local", () -> "true");
    registry.add("app.ingest.local-storage-dir", () -> armazenamento.toString());
  }

  @Autowired private ConsultaHibridaService consulta;
  @Autowired private IngestaoDocumentoService ingestao;
  @Autowired private JdbcTemplate jdbc;
  @MockitoSpyBean private ExtratorTextoAdapter extratorIngestao;

  private final JsonMapper json = JsonMapper.builder().build();
  private final ExtratorTextoAdapter extrator = new ExtratorTextoAdapter();

  @Test
  void medirExtracaoERecuperacao() throws Exception {
    var diretorio = Path.of("target", "layout-pdfs");
    var fixtures =
        json.readTree(Files.readString(Path.of("..", "avaliacoes", "layout", "casos.json")));
    var casos = new ArrayList<Caso>();
    var rodadaPaginas = 0;
    for (var fixture : fixtures) {
      String id = fixture.path("id").asString();
      assertThat(ID.matcher(id).matches()).isTrue();
      byte[] pdf = Files.readAllBytes(diretorio.resolve(id + ".pdf"));
      int paginas;
      try (var documento = Loader.loadPDF(pdf)) {
        paginas = documento.getNumberOfPages();
      }
      assertThat(paginas).isEqualTo(fixture.path("paginas").size());
      assertThat(paginas).isPositive();
      rodadaPaginas += paginas;
      casos.add(new Caso(id, fixture, pdf, paginas));
    }
    assertThat(casos).isNotEmpty();
    assertThat(rodadaPaginas).isLessThanOrEqualTo(MAX_PAGINAS_FATURAVEIS_POR_RODADA);
    var registros = new ArrayList<String>();
    medirMetodo("pdfbox-local", new LocalOcrAdapter(), casos, registros);
    Files.write(SAIDA, registros);
    if (Boolean.getBoolean("benchmark.layout.cloud")) {
      medirMetodo("document-ai-layout", criarLayoutParser(), casos, registros);
      Files.write(SAIDA, registros);
    }
  }

  private void medirMetodo(String metodo, OcrPort ocr, List<Caso> casos, List<String> registros) {
    UUID usuario = UuidV7.gerar();
    jdbc.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, 'Benchmark', 'hash')",
        usuario,
        usuario + "@exemplo.test");
    var indexados = new ArrayList<Medicao>();
    boolean cloud = ocr.usarLayoutPdf();
    for (Caso caso : casos) {
      if (!cloud) {
        extrator.extrair(TipoArquivo.PDF, caso.pdf(), ocr);
      }
      var tempos = new ArrayList<Double>();
      List<BlocoExtraido> blocos = List.of();
      for (int i = 0; i < (cloud ? RODADAS_CLOUD : RODADAS_LOCAIS); i++) {
        long inicio = System.nanoTime();
        var resultado = extrator.extrair(TipoArquivo.PDF, caso.pdf(), ocr);
        tempos.add((System.nanoTime() - inicio) / 1_000_000.0);
        if (i == 0) {
          blocos = resultado;
        }
      }

      // Reúsa a primeira extração para executar o pipeline real de indexação sem outra chamada.
      doReturn(blocos)
          .when(extratorIngestao)
          .extrair(eq(TipoArquivo.PDF), any(byte[].class), any(OcrPort.class));
      UUID documento =
          ingestao
              .registrarUpload(
                  usuario, caso.id() + ".pdf", "application/pdf", "benchmark", caso.pdf())
              .id();
      indexados.add(new Medicao(caso, documento, blocos, tempos));
    }

    for (Medicao medicao : indexados) {
      Caso caso = medicao.caso();
      String pergunta = caso.fixture().path("consulta").asString();
      String esperado = caso.fixture().path("resposta").asString();
      int pagina = caso.fixture().path("pagina").asInt();
      var candidatos = consulta.buscar(usuario, pergunta, null, 5);
      int rank = 0;
      for (int i = 0; i < candidatos.size(); i++) {
        var candidato = candidatos.get(i);
        if (medicao.documento().equals(candidato.documentoId())
            && candidato.paginaInicio() != null
            && candidato.paginaFim() != null
            && candidato.paginaInicio() <= pagina
            && candidato.paginaFim() >= pagina) {
          rank = i + 1;
          break;
        }
      }
      var calculo = CalculadoraTabela.calcular(pergunta, candidatos);
      boolean respostaCorreta =
          calculo
              .filter(c -> medicao.documento().equals(c.citacao().documentoId()))
              .filter(c ->
                  Pattern.compile("(?<![0-9])" + Pattern.quote(esperado) + "(?![0-9])")
                      .matcher(c.resposta())
                      .find())
              .isPresent();

      var registro = new LinkedHashMap<String, Object>();
      registro.put("extrator", metodo);
      registro.put("caso", caso.id());
      registro.put("linhas", linhasMarkdown(medicao.blocos()));
      registro.put(
          "latencia_ms",
          medicao.tempos().stream().mapToDouble(Double::doubleValue).average().orElseThrow());
      registro.put("latencias_ms", medicao.tempos());
      registro.put("rank_pagina", rank);
      registro.put("resposta_correta", respostaCorreta);
      registro.put("calculou", calculo.isPresent());
      registro.put("paginas", caso.paginas());
      registro.put("custo_estimado", cloud ? caso.paginas() * RODADAS_CLOUD * USD_POR_PAGINA : 0.0);
      registros.add(json.writeValueAsString(registro));
    }
  }

  private static List<List<String>> linhasMarkdown(List<BlocoExtraido> blocos) {
    return blocos.stream()
        .flatMap(bloco -> bloco.texto().lines())
        .map(String::strip)
        .filter(linha -> linha.startsWith("|") && linha.endsWith("|"))
        .map(linha ->
            List.of(DIVISAO_CELULAS.split(linha.substring(1, linha.length() - 1), -1)).stream()
                .map(String::strip)
                .map(celula -> celula.replace("\\|", "|"))
                .toList())
        .filter(celulas -> celulas.size() > 1)
        .filter(
            celulas -> celulas.stream().anyMatch(celula -> !SEPARADOR.matcher(celula).matches()))
        .toList();
  }

  private static OcrPort criarLayoutParser() {
    String projeto = System.getenv("BENCHMARK_GCP_PROJECT");
    String processador = System.getenv("BENCHMARK_LAYOUT_PROCESSOR");
    assertThat(projeto).isNotBlank();
    assertThat(processador).isNotBlank();
    assertThat(processador).matches("[a-z0-9]+");
    var props =
        new GcpProperties(
            projeto, null, null, null, "us", null, null, null, null, null, null, null, null, 90);
    return new GcpDocumentAiOcrAdapter(
        props, new GcpCredentialsProvider(props), JsonMapper.builder().build(), processador);
  }

  private record Caso(String id, JsonNode fixture, byte[] pdf, int paginas) {}

  private record Medicao(
      Caso caso, UUID documento, List<BlocoExtraido> blocos, List<Double> tempos) {}
}
