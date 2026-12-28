package io.github.krsoliveira.rag.infrastructure.gcp;

import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.port.FilaIngestaoPort;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/** Processamento síncrono para testes locais com serviços GCP reais. */
@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "gcp")
@ConditionalOnExpression("${app.ingest.sync-local:false}")
public class GcpFilaIngestaoLocalAdapter implements FilaIngestaoPort {

  private final IngestaoDocumentoService ingestaoService;

  public GcpFilaIngestaoLocalAdapter(@Lazy IngestaoDocumentoService ingestaoService) {
    this.ingestaoService = ingestaoService;
  }

  @Override
  public void enfileirarIngestao(
      UUID usuarioId, UUID documentoId, int versao, String chaveIdempotencia) {
    ingestaoService.processarIngestao(usuarioId, documentoId, versao);
  }
}
