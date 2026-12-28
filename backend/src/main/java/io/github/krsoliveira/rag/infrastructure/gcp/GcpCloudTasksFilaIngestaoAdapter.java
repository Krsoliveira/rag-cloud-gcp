package io.github.krsoliveira.rag.infrastructure.gcp;

import com.google.api.gax.core.FixedCredentialsProvider;
import com.google.cloud.tasks.v2.CloudTasksClient;
import com.google.cloud.tasks.v2.CloudTasksSettings;
import com.google.cloud.tasks.v2.HttpMethod;
import com.google.cloud.tasks.v2.HttpRequest;
import com.google.cloud.tasks.v2.OidcToken;
import com.google.cloud.tasks.v2.QueueName;
import com.google.cloud.tasks.v2.Task;
import com.google.protobuf.ByteString;
import io.github.krsoliveira.rag.domain.port.FilaIngestaoPort;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import io.github.krsoliveira.rag.infrastructure.observability.CorrelationIdFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "gcp")
@ConditionalOnExpression("!${app.ingest.sync-local:false}")
public class GcpCloudTasksFilaIngestaoAdapter implements FilaIngestaoPort {

  private final GcpProperties properties;
  private final GcpCredentialsProvider credentialsProvider;
  private final String audiencia;

  public GcpCloudTasksFilaIngestaoAdapter(
      GcpProperties properties,
      GcpCredentialsProvider credentialsProvider,
      @Value("${app.gcp.tasks-oidc-audience:}") String audiencia) {
    this.properties = properties;
    this.credentialsProvider = credentialsProvider;
    this.audiencia = audiencia;
  }

  @Override
  public void enfileirarIngestao(
      UUID usuarioId, UUID documentoId, int versao, String chaveIdempotencia) {
    String projectId = credentialsProvider.exigirProjectId();
    String location = exigir(properties.tasksLocation(), "GCP_TASKS_LOCATION");
    String queue = exigir(properties.tasksQueue(), "GCP_TASKS_QUEUE");
    String workerUrl = exigir(properties.tasksWorkerUrl(), "GCP_TASKS_WORKER_URL");
    String saEmail =
        exigir(properties.tasksServiceAccountEmail(), "GCP_TASKS_SERVICE_ACCOUNT_EMAIL");

    String payload =
        """
        {"usuarioId":"%s","documentoId":"%s","versao":%d}
        """
            .formatted(usuarioId, documentoId, versao)
            .trim();

    HttpRequest.Builder reqBuilder =
        HttpRequest.newBuilder()
            .setUrl(workerUrl)
            .setHttpMethod(HttpMethod.POST)
            .putHeaders("Content-Type", "application/json")
            .putHeaders("Idempotency-Key", chaveIdempotencia)
            .setBody(ByteString.copyFrom(payload, StandardCharsets.UTF_8))
            .setOidcToken(
                OidcToken.newBuilder()
                    .setServiceAccountEmail(saEmail)
                    .setAudience(
                        audiencia == null || audiencia.isBlank() ? workerUrl : audiencia.trim())
                    .build());

    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId != null && !correlationId.isBlank()) {
      reqBuilder.putHeaders(CorrelationIdFilter.HEADER_CORRELATION_ID, correlationId);
    }

    Task task = Task.newBuilder().setHttpRequest(reqBuilder.build()).build();
    try {
      CloudTasksSettings settings =
          CloudTasksSettings.newBuilder()
              .setCredentialsProvider(
                  FixedCredentialsProvider.create(credentialsProvider.carregarCredenciais()))
              .build();
      try (CloudTasksClient client = CloudTasksClient.create(settings)) {
        client.createTask(QueueName.of(projectId, location, queue), task);
      }
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao enfileirar tarefa no Cloud Tasks.", ex);
    }
  }

  private String exigir(String valor, String nomeVar) {
    if (valor == null || valor.isBlank()) {
      throw new IllegalStateException(nomeVar + " é obrigatório quando provider=gcp.");
    }
    return valor.trim();
  }
}
