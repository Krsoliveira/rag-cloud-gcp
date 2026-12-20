package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.exception.IngestaoIrrecuperavelException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint interno acionado pela fila Cloud Tasks (OIDC). Erros irrecuperáveis retornam 200 para
 * não ciclar a fila; erros transitórios retornam 503 para acionar retry exponencial.
 */
@RestController
@RequestMapping("/api/v1/internal/ingestao")
public class IngestaoWorkerController {

  private static final Logger log = LoggerFactory.getLogger(IngestaoWorkerController.class);

  private final IngestaoDocumentoService ingestaoService;

  public IngestaoWorkerController(IngestaoDocumentoService ingestaoService) {
    this.ingestaoService = ingestaoService;
  }

  @PostMapping("/processar")
  public ResponseEntity<Map<String, String>> processar(@Valid @RequestBody WorkerPayload payload) {
    try {
      ingestaoService.processarIngestao(
          payload.usuarioId(), payload.documentoId(), payload.versao());
      return ResponseEntity.ok(Map.of("status", "INDEXADO"));
    } catch (IngestaoIrrecuperavelException ex) {
      log.warn(
          "Ingestao irrecuperavel documentoId={} codigo={}", payload.documentoId(), ex.getCodigo());
      return ResponseEntity.ok(Map.of("status", "ERRO", "codigo", ex.getCodigo()));
    } catch (RuntimeException ex) {
      log.error("Falha transitoria na ingestao documentoId={}", payload.documentoId(), ex);
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "RETRY"));
    }
  }

  public record WorkerPayload(
      @NotNull UUID usuarioId, @NotNull UUID documentoId, @Min(1) int versao) {}
}
