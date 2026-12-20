package io.github.krsoliveira.rag.infrastructure.gcp;

import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import io.github.krsoliveira.rag.infrastructure.config.RagProperties;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adaptador REST do Vertex AI Embeddings com task_type assimétrico (RETRIEVAL_DOCUMENT vs
 * RETRIEVAL_QUERY), outputDimensionality, normalização L2 e retry para 429/503.
 */
@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "gcp")
public class GcpVertexEmbeddingAdapter implements EmbeddingPort {

  private static final int MAX_TENTATIVAS = 3;

  private final GcpProperties gcpProperties;
  private final RagProperties ragProperties;
  private final GcpCredentialsProvider credentialsProvider;
  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  public GcpVertexEmbeddingAdapter(
      GcpProperties gcpProperties,
      RagProperties ragProperties,
      GcpCredentialsProvider credentialsProvider,
      ObjectMapper objectMapper) {
    this.gcpProperties = gcpProperties;
    this.ragProperties = ragProperties;
    this.credentialsProvider = credentialsProvider;
    this.objectMapper = objectMapper;
    this.httpClient =
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(gcpProperties.httpTimeoutSeconds()))
            .build();
  }

  @Override
  public List<float[]> gerarEmbeddings(List<String> textos, TipoTarefaEmbedding tipoTarefa) {
    if (textos == null || textos.isEmpty()) {
      return List.of();
    }
    String projectId = credentialsProvider.exigirProjectId();
    String location = gcpProperties.location();
    String modelo = gcpProperties.embeddingModel();
    int dim = ragProperties.embeddingDimension();

    URI endpoint =
        URI.create(
            "https://"
                + location
                + "-aiplatform.googleapis.com/v1/projects/"
                + projectId
                + "/locations/"
                + location
                + "/publishers/google/models/"
                + modelo
                + ":predict");

    List<Map<String, Object>> instances =
        textos.stream()
            .map(t -> Map.<String, Object>of("content", t, "task_type", tipoTarefa.name()))
            .toList();

    String body =
        objectMapper.writeValueAsString(
            Map.of("instances", instances, "parameters", Map.of("outputDimensionality", dim)));

    String json = executarComRetry(endpoint, body);
    JsonNode predictions = objectMapper.readTree(json).path("predictions");
    List<float[]> vetores = new ArrayList<>(predictions.size());
    for (JsonNode pred : predictions) {
      JsonNode values = pred.path("embeddings").path("values");
      float[] vetor = new float[values.size()];
      for (int i = 0; i < values.size(); i++) {
        vetor[i] = (float) values.get(i).asDouble();
      }
      if (vetor.length != dim) {
        throw new IllegalStateException(
            "Dimensão de embedding retornada diverge de " + dim + ": " + vetor.length);
      }
      normalizarL2(vetor);
      vetores.add(vetor);
    }
    return vetores;
  }

  @Override
  public String versaoModelo() {
    return ragProperties.embeddingModelVersion();
  }

  @Override
  public int dimensao() {
    return ragProperties.embeddingDimension();
  }

  private String executarComRetry(URI endpoint, String body) {
    for (int tentativa = 1; tentativa <= MAX_TENTATIVAS; tentativa++) {
      try {
        HttpRequest req =
            HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(gcpProperties.httpTimeoutSeconds()))
                .header("Authorization", "Bearer " + credentialsProvider.obterAccessToken())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
          return resp.body();
        }
        if ((resp.statusCode() == 429 || resp.statusCode() >= 500) && tentativa < MAX_TENTATIVAS) {
          aguardarBackoff(tentativa);
          continue;
        }
        throw new IllegalStateException("Vertex AI Embeddings retornou HTTP " + resp.statusCode());
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException("Chamada de embeddings interrompida.", ex);
      } catch (IOException ex) {
        if (tentativa >= MAX_TENTATIVAS) {
          throw new IllegalStateException("Falha de rede no Vertex AI Embeddings.", ex);
        }
        aguardarBackoff(tentativa);
      }
    }
    throw new IllegalStateException("Vertex AI Embeddings excedeu tentativas de retry.");
  }

  private void normalizarL2(float[] vetor) {
    double soma = 0.0;
    for (float v : vetor) {
      soma += (double) v * v;
    }
    if (soma == 0.0) {
      return;
    }
    double norma = Math.sqrt(soma);
    for (int i = 0; i < vetor.length; i++) {
      vetor[i] = (float) (vetor[i] / norma);
    }
  }

  private void aguardarBackoff(int tentativa) {
    try {
      Thread.sleep(300L * (1L << (tentativa - 1)));
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    }
  }
}
