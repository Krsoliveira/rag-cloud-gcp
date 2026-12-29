package io.github.krsoliveira.rag.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class ProductionConfigContractTest {

  @Test
  void configuracaoBaseNaoDeveDefinirPerfilDefaultDevNemExporDetalhesDeSaude() throws IOException {
    String yaml =
        new ClassPathResource("application.yml").getContentAsString(StandardCharsets.UTF_8);

    assertThat(yaml).doesNotContain("profiles:\n    default:");
    assertThat(yaml).doesNotContain("spring.profiles.default");
    assertThat(yaml).contains("show-details: never");
    assertThat(yaml).contains("include: readinessState,db");
    assertThat(yaml).contains("console: logstash");
    assertThat(yaml).contains("provider: ${APP_CLOUD_PROVIDER:gcp}");
    assertThat(yaml).contains("jwt-secret: ${JWT_SECRET}");
    assertThat(yaml).contains("gemini-model: ${GCP_VERTEX_GEMINI_MODEL:gemini-3.5-flash}");
    assertThat(yaml)
        .contains(
            "gemini-location: ${GCP_VERTEX_GEMINI_LOCATION:${GCP_LOCATION:southamerica-east1}}");
    assertThat(yaml).contains("enabled: false");
  }
}
