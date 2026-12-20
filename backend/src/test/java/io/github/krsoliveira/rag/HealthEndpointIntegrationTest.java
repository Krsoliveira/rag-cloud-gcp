package io.github.krsoliveira.rag;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.infrastructure.persistence.AbstractPgVectorIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class HealthEndpointIntegrationTest extends AbstractPgVectorIntegrationTest {

  @Autowired private TestRestTemplate restTemplate;

  @Test
  void deveResponderHealthLivenessEReadinessSemExporDetalhes() {
    for (String caminho : ListPaths.PATHS) {
      ResponseEntity<String> resposta = restTemplate.getForEntity(caminho, String.class);

      assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(resposta.getHeaders().getFirst("Cross-Origin-Resource-Policy"))
          .isEqualTo("same-origin");
      assertThat(resposta.getBody()).contains("\"status\":\"UP\"");
      assertThat(resposta.getBody()).doesNotContain("components");
      assertThat(resposta.getBody()).doesNotContain("details");
    }
  }

  private static final class ListPaths {
    private static final String[] PATHS = {"/health", "/health/liveness", "/health/readiness"};
  }
}
