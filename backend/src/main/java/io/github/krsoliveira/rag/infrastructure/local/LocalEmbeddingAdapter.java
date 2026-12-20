package io.github.krsoliveira.rag.infrastructure.local;

import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.infrastructure.config.RagProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Adaptador determinístico local (hashing de tokens + normalização L2) para dev e testes. */
@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "local")
public class LocalEmbeddingAdapter implements EmbeddingPort {

  private final RagProperties ragProperties;

  public LocalEmbeddingAdapter(RagProperties ragProperties) {
    this.ragProperties = ragProperties;
  }

  @Override
  public List<float[]> gerarEmbeddings(List<String> textos, TipoTarefaEmbedding tipoTarefa) {
    if (textos == null || textos.isEmpty()) {
      return List.of();
    }
    return textos.stream().map(this::embedar).toList();
  }

  @Override
  public String versaoModelo() {
    return ragProperties.embeddingModelVersion();
  }

  @Override
  public int dimensao() {
    return ragProperties.embeddingDimension();
  }

  private float[] embedar(String texto) {
    int dim = ragProperties.embeddingDimension();
    float[] vetor = new float[dim];
    String normalizado = normalizar(texto);
    if (normalizado.isEmpty()) {
      vetor[0] = 1.0f;
      return vetor;
    }
    for (String token : normalizado.split("\\s+")) {
      if (token.length() < 2) {
        continue;
      }
      byte[] hash = sha256(token);
      int idx = (((hash[0] & 0xFF) << 8) | (hash[1] & 0xFF)) % dim;
      float sinal = (hash[2] & 1) == 0 ? 1.0f : -1.0f;
      vetor[idx] += sinal;
    }
    normalizarL2(vetor);
    return vetor;
  }

  private String normalizar(String texto) {
    if (texto == null) {
      return "";
    }
    String semAcento =
        Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    return semAcento.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").trim();
  }

  private void normalizarL2(float[] vetor) {
    double somaQuadrados = 0.0;
    for (float v : vetor) {
      somaQuadrados += (double) v * v;
    }
    if (somaQuadrados == 0.0) {
      vetor[0] = 1.0f;
      return;
    }
    double norma = Math.sqrt(somaQuadrados);
    for (int i = 0; i < vetor.length; i++) {
      vetor[i] = (float) (vetor[i] / norma);
    }
  }

  private byte[] sha256(String token) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      return md.digest(token.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", e);
    }
  }
}
