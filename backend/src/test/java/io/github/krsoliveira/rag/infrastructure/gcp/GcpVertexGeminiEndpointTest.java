package io.github.krsoliveira.rag.infrastructure.gcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GcpVertexGeminiEndpointTest {
  @Test
  void selecionaHostsPorLocalizacao() {
    assertThat(GcpVertexGeminiAdapter.hostParaLocalizacao("global"))
        .isEqualTo("aiplatform.googleapis.com");
    assertThat(GcpVertexGeminiAdapter.hostParaLocalizacao("us"))
        .isEqualTo("aiplatform.us.rep.googleapis.com");
    assertThat(GcpVertexGeminiAdapter.hostParaLocalizacao("eu"))
        .isEqualTo("aiplatform.eu.rep.googleapis.com");
    assertThat(GcpVertexGeminiAdapter.hostParaLocalizacao("us-central1"))
        .isEqualTo("us-central1-aiplatform.googleapis.com");
  }
}
