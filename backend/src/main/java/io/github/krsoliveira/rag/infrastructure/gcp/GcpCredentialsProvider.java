package io.github.krsoliveira.rag.infrastructure.gcp;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Resolve credenciais GCP priorizando Application Default Credentials (ADC / Workload Identity
 * Federation em Cloud Run). Arquivo JSON é aceito apenas para desenvolvimento local.
 */
@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "gcp")
public class GcpCredentialsProvider {

  private static final String SCOPE_CLOUD_PLATFORM =
      "https://www.googleapis.com/auth/cloud-platform";

  private final GcpProperties properties;

  public GcpCredentialsProvider(GcpProperties properties) {
    this.properties = properties;
  }

  public GoogleCredentials carregarCredenciais() {
    try {
      GoogleCredentials base;
      if (properties.credentialsPath() != null && !properties.credentialsPath().isBlank()) {
        Path path = Path.of(properties.credentialsPath().trim());
        try (InputStream in = Files.newInputStream(path)) {
          base = ServiceAccountCredentials.fromStream(in);
        }
      } else {
        base = GoogleCredentials.getApplicationDefault();
      }
      return base.createScoped(List.of(SCOPE_CLOUD_PLATFORM));
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao carregar credenciais GCP.", ex);
    }
  }

  public String obterAccessToken() {
    try {
      GoogleCredentials creds = carregarCredenciais();
      creds.refreshIfExpired();
      return creds.getAccessToken().getTokenValue();
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao obter access token OAuth2 do GCP.", ex);
    }
  }

  public String exigirProjectId() {
    if (properties.projectId() == null || properties.projectId().isBlank()) {
      throw new IllegalStateException("GCP_PROJECT_ID é obrigatório quando provider=gcp.");
    }
    return properties.projectId().trim();
  }
}
