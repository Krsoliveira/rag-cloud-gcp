package io.github.krsoliveira.rag.infrastructure.local;

import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.port.FilaIngestaoPort;
import io.github.krsoliveira.rag.infrastructure.config.IngestProperties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "local")
public class LocalFilaIngestaoAdapter implements FilaIngestaoPort {

  private static final Logger log = LoggerFactory.getLogger(LocalFilaIngestaoAdapter.class);

  private final IngestProperties ingestProperties;
  private final IngestaoDocumentoService ingestaoDocumentoService;

  public LocalFilaIngestaoAdapter(
      IngestProperties ingestProperties, @Lazy IngestaoDocumentoService ingestaoDocumentoService) {
    this.ingestProperties = ingestProperties;
    this.ingestaoDocumentoService = ingestaoDocumentoService;
  }

  @Override
  public void enfileirarIngestao(
      UUID usuarioId, UUID documentoId, int versao, String chaveIdempotencia) {
    if (ingestProperties.syncLocal()) {
      ingestaoDocumentoService.processarIngestao(usuarioId, documentoId, versao);
      return;
    }
    CompletableFuture.runAsync(() -> {
      try {
        ingestaoDocumentoService.processarIngestao(usuarioId, documentoId, versao);
      } catch (RuntimeException ex) {
        log.warn(
            "Falha na ingestao assincrona local documentoId={} chave={}",
            documentoId,
            chaveIdempotencia,
            ex);
      }
    });
  }
}
