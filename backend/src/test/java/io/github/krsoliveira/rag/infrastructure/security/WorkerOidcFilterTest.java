package io.github.krsoliveira.rag.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class WorkerOidcFilterTest {

  private final WorkerOidcVerifier verifier = mock(WorkerOidcVerifier.class);
  private final WorkerOidcFilter filter = new WorkerOidcFilter(verifier);

  @AfterEach
  void limparContexto() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void rejeitaJwtDeUsuarioESemToken() throws Exception {
    for (String token : new String[] {"", "Bearer jwt-de-usuario"}) {
      var request = new MockHttpServletRequest("POST", "/api/v1/internal/ingestao/processar");
      if (!token.isEmpty()) request.addHeader("Authorization", token);
      var response = new MockHttpServletResponse();
      AtomicBoolean passou = new AtomicBoolean();
      filter.doFilter(request, response, (req, res) -> passou.set(true));
      assertThat(response.getStatus()).isEqualTo(401);
      assertThat(passou).isFalse();
    }
  }

  @Test
  void autorizaSomenteIdentidadeVerificada() throws Exception {
    when(verifier.autorizado("oidc-valido")).thenReturn(true);
    var request = new MockHttpServletRequest("POST", "/api/v1/internal/ingestao/processar");
    request.addHeader("Authorization", "Bearer oidc-valido");
    FilterChain chain =
        (req, res) ->
            assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting(Object::toString)
                .containsExactly("ROLE_WORKER");
    filter.doFilter(request, new MockHttpServletResponse(), chain);
  }

  @Test
  void exigeEmailVerificadoESujeitoEExpiracao() {
    assertThat(
            WorkerOidcVerifier.identidadePermitida(
                "sub", 123L, "sa@example.test", true, "sa@example.test"))
        .isTrue();
    assertThat(
            WorkerOidcVerifier.identidadePermitida(
                "sub", 123L, "outro@example.test", true, "sa@example.test"))
        .isFalse();
    assertThat(
            WorkerOidcVerifier.identidadePermitida(
                "sub", null, "sa@example.test", true, "sa@example.test"))
        .isFalse();
    assertThat(
            WorkerOidcVerifier.identidadePermitida(
                "sub", 123L, "sa@example.test", false, "sa@example.test"))
        .isFalse();
  }
}
