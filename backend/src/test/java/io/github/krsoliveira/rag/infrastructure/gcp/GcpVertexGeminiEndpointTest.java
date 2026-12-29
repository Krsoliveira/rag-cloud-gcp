package io.github.krsoliveira.rag.infrastructure.gcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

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

  @Test
  void validaLocalizacaoDoModeloSemAlterarConfiguracoesPersonalizadas() {
    for (String localizacao : new String[] {"us", "eu", "global", "asia-south1"}) {
      assertThatCode(() ->
              GcpVertexGeminiAdapter.validarModeloLocalizacao("gemini-3.5-flash", localizacao))
          .doesNotThrowAnyException();
    }
    assertThatThrownBy(() ->
            GcpVertexGeminiAdapter.validarModeloLocalizacao("gemini-3.5-flash", "us-central1"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("GCP_VERTEX_GEMINI_LOCATION");
    assertThatCode(() ->
            GcpVertexGeminiAdapter.validarModeloLocalizacao("modelo-personalizado", "us-central1"))
        .doesNotThrowAnyException();
  }

  @Test
  void provedorLocalNaoInicializaAdaptadorGemini() {
    new ApplicationContextRunner()
        .withUserConfiguration(GcpVertexGeminiAdapter.class)
        .withPropertyValues("app.cloud.provider=local")
        .run(contexto -> assertThat(contexto).doesNotHaveBean(GcpVertexGeminiAdapter.class));
  }
}
