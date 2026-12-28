package io.github.krsoliveira.rag.infrastructure.gcp;

import io.github.krsoliveira.rag.domain.port.OcrPort;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adaptador REST do Google Document AI com fatiamento automático em lotes de até 30 páginas e retry
 * exponencial para erros transitórios (429/503).
 */
@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "gcp")
public class GcpDocumentAiOcrAdapter implements OcrPort {

  private static final int MAX_PAGINAS_POR_REQUISICAO = 15;
  private static final int MAX_TENTATIVAS = 3;

  private final GcpProperties properties;
  private final GcpCredentialsProvider credentialsProvider;
  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;
  private final String layoutProcessorId;

  public GcpDocumentAiOcrAdapter(
      GcpProperties properties,
      GcpCredentialsProvider credentialsProvider,
      ObjectMapper objectMapper,
      @Value("${app.gcp.document-ai-layout-processor-id:}") String layoutProcessorId) {
    this.properties = properties;
    this.credentialsProvider = credentialsProvider;
    this.objectMapper = objectMapper;
    this.layoutProcessorId = layoutProcessorId;
    this.httpClient =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(properties.httpTimeoutSeconds()))
            .build();
  }

  @Override
  public boolean usarLayoutPdf() {
    return layoutProcessorId != null && !layoutProcessorId.isBlank();
  }

  @Override
  public List<PaginaExtraida> extrairTextoPdf(byte[] conteudoPdf) {
    String projectId = credentialsProvider.exigirProjectId();
    String location = exigir(properties.documentAiLocation(), "GCP_DOCUMENT_AI_LOCATION");
    String processorId =
        usarLayoutPdf()
            ? layoutProcessorId.trim()
            : exigir(properties.documentAiProcessorId(), "GCP_DOCUMENT_AI_PROCESSOR_ID");

    URI endpoint =
        URI.create(
            "https://"
                + location
                + "-documentai.googleapis.com/"
                + (usarLayoutPdf() ? "v1beta3" : "v1")
                + "/projects/"
                + projectId
                + "/locations/"
                + location
                + "/processors/"
                + processorId
                + ":process");

    List<PaginaExtraida> todasPaginas = new ArrayList<>();
    try (PDDocument doc = Loader.loadPDF(conteudoPdf)) {
      int total = doc.getNumberOfPages();
      for (int inicio = 0; inicio < total; inicio += MAX_PAGINAS_POR_REQUISICAO) {
        int fim = Math.min(inicio + MAX_PAGINAS_POR_REQUISICAO, total);
        byte[] fatiaPdf = extrairFatiaPdf(doc, inicio, fim);
        JsonNode documento = chamarDocumentAi(endpoint, fatiaPdf);
        if (usarLayoutPdf()) {
          List<PaginaExtraida> paginas = DocumentAiLayoutFormatter.formatar(documento, inicio);
          if (paginas.isEmpty()) {
            throw new IllegalStateException("Layout Parser não retornou blocos estruturados.");
          }
          todasPaginas.addAll(paginas);
        } else {
          adicionarPaginasOcr(documento, inicio, todasPaginas);
        }
      }
      return todasPaginas;
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao fatiar PDF para Document AI.", ex);
    }
  }

  private byte[] extrairFatiaPdf(PDDocument origem, int inicioZeroBased, int fimExclusivo)
      throws IOException {
    try (PDDocument fatia = new PDDocument();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      for (int i = inicioZeroBased; i < fimExclusivo; i++) {
        fatia.addPage(origem.getPage(i));
      }
      fatia.save(out);
      return out.toByteArray();
    }
  }

  private void adicionarPaginasOcr(JsonNode documento, int inicio, List<PaginaExtraida> destino) {
    String texto = documento.path("text").asString("");
    JsonNode paginas = documento.path("pages");
    if (!paginas.isArray() || paginas.isEmpty()) {
      if (!texto.isBlank()) {
        destino.add(new PaginaExtraida(inicio + 1, texto));
      }
      return;
    }
    int numero = 0;
    for (JsonNode pagina : paginas) {
      numero++;
      StringBuilder trecho = new StringBuilder();
      for (JsonNode segmento : pagina.path("layout").path("textAnchor").path("textSegments")) {
        int de = segmento.path("startIndex").asInt(0);
        int ate = segmento.path("endIndex").asInt(0);
        int tamanho = texto.codePointCount(0, texto.length());
        if (de >= 0 && ate >= de && ate <= tamanho) {
          trecho.append(texto, texto.offsetByCodePoints(0, de), texto.offsetByCodePoints(0, ate));
        }
      }
      if (!trecho.isEmpty()) {
        destino.add(
            new PaginaExtraida(
                inicio + pagina.path("pageNumber").asInt(numero), trecho.toString()));
      }
    }
  }

  private JsonNode chamarDocumentAi(URI endpoint, byte[] pdfBytes) {
    String body =
        objectMapper.writeValueAsString(
            Map.of(
                "rawDocument",
                Map.of(
                    "content",
                    Base64.getEncoder().encodeToString(pdfBytes),
                    "mimeType",
                    "application/pdf")));
    for (int tentativa = 1; tentativa <= MAX_TENTATIVAS; tentativa++) {
      try {
        HttpRequest req =
            HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(properties.httpTimeoutSeconds()))
                .header("Authorization", "Bearer " + credentialsProvider.obterAccessToken())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
          JsonNode root = objectMapper.readTree(resp.body());
          return root.path("document");
        }
        if ((resp.statusCode() == 429 || resp.statusCode() >= 500) && tentativa < MAX_TENTATIVAS) {
          aguardarBackoff(tentativa);
          continue;
        }
        throw new IllegalStateException("Document AI retornou HTTP " + resp.statusCode());
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException("Chamada ao Document AI interrompida.", ex);
      } catch (IOException ex) {
        if (tentativa >= MAX_TENTATIVAS) {
          throw new IllegalStateException("Falha de rede ao chamar Document AI.", ex);
        }
        aguardarBackoff(tentativa);
      }
    }
    throw new IllegalStateException("Document AI excedeu tentativas de retry.");
  }

  private void aguardarBackoff(int tentativa) {
    try {
      Thread.sleep(300L * (1L << (tentativa - 1)));
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }

  private String exigir(String valor, String nomeVar) {
    if (valor == null || valor.isBlank()) {
      throw new IllegalStateException(nomeVar + " é obrigatório quando provider=gcp.");
    }
    return valor.trim();
  }
}
