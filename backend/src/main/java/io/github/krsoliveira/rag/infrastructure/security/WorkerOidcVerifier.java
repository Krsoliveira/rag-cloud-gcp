package io.github.krsoliveira.rag.infrastructure.security;

import com.google.auth.oauth2.TokenVerifier;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Valida a identidade Google autorizada a executar tarefas de ingestão. */
@Component
public class WorkerOidcVerifier {

  private static final String EMISSOR = "https://accounts.google.com";

  private final TokenVerifier verifier;
  private final String emailEsperado;

  public WorkerOidcVerifier(
      GcpProperties properties, @Value("${app.gcp.tasks-oidc-audience:}") String audiencia) {
    emailEsperado = properties.tasksServiceAccountEmail();
    String aud = audiencia == null || audiencia.isBlank() ? properties.tasksWorkerUrl() : audiencia;
    verifier =
        emailEsperado == null || emailEsperado.isBlank() || aud == null || aud.isBlank()
            ? null
            : TokenVerifier.newBuilder().setAudience(aud.trim()).setIssuer(EMISSOR).build();
  }

  public boolean autorizado(String token) {
    if (verifier == null || token == null || token.isBlank()) {
      return false;
    }
    try {
      var payload = verifier.verify(token).getPayload();
      return identidadePermitida(
          payload.getSubject(),
          payload.getExpirationTimeSeconds(),
          payload.get("email"),
          payload.get("email_verified"),
          emailEsperado.trim());
    } catch (TokenVerifier.VerificationException | IllegalArgumentException ex) {
      return false;
    }
  }

  static boolean identidadePermitida(
      String subject, Long expiracao, Object email, Object emailVerificado, String esperado) {
    return subject != null
        && !subject.isBlank()
        && expiracao != null
        && esperado.equals(email)
        && Boolean.TRUE.equals(emailVerificado);
  }
}
