package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.model.Documento;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.infrastructure.security.UsuarioAutenticado;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/documentos")
public class DocumentoController {

  private final IngestaoDocumentoService ingestaoService;

  public DocumentoController(IngestaoDocumentoService ingestaoService) {
    this.ingestaoService = ingestaoService;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<DocumentoResponse> upload(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @RequestPart("arquivo") MultipartFile arquivo,
      @RequestParam(value = "categoria", required = false) String categoria)
      throws IOException {
    Documento doc =
        ingestaoService.registrarUpload(
            principal.usuarioId(),
            arquivo.getOriginalFilename(),
            arquivo.getContentType(),
            categoria,
            arquivo.getBytes());
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(toResponse(doc));
  }

  @GetMapping
  public PaginaResultado<DocumentoResponse> listar(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @RequestParam(value = "categoria", required = false) String categoria,
      @RequestParam(value = "pagina", defaultValue = "0") int pagina,
      @RequestParam(value = "tamanho", defaultValue = "20") int tamanho) {
    PaginaResultado<Documento> res =
        ingestaoService.listarDocumentos(principal.usuarioId(), categoria, pagina, tamanho);
    List<DocumentoResponse> itens = res.itens().stream().map(this::toResponse).toList();
    return new PaginaResultado<>(itens, res.pagina(), res.tamanho(), res.total());
  }

  @GetMapping("/{id}")
  public DocumentoResponse obter(
      @AuthenticationPrincipal UsuarioAutenticado principal, @PathVariable("id") UUID id) {
    return toResponse(ingestaoService.obterDocumento(principal.usuarioId(), id));
  }

  @GetMapping("/{id}/chunks")
  public PaginaResultado<ChunkResponse> listarChunks(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @PathVariable("id") UUID id,
      @RequestParam(value = "pagina", defaultValue = "0") int pagina,
      @RequestParam(value = "tamanho", defaultValue = "20") int tamanho) {
    PaginaResultado<DocumentoChunk> res =
        ingestaoService.listarChunks(principal.usuarioId(), id, pagina, tamanho);
    List<ChunkResponse> itens =
        res.itens().stream()
            .map(c ->
                new ChunkResponse(
                    c.id(),
                    c.chunkIndex(),
                    c.paginaInicio(),
                    c.paginaFim(),
                    c.secao(),
                    c.conteudo(),
                    c.tokenCount(),
                    c.embeddingModelVersion()))
            .toList();
    return new PaginaResultado<>(itens, res.pagina(), res.tamanho(), res.total());
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> remover(
      @AuthenticationPrincipal UsuarioAutenticado principal, @PathVariable("id") UUID id) {
    ingestaoService.removerDocumento(principal.usuarioId(), id);
    return ResponseEntity.noContent().build();
  }

  private DocumentoResponse toResponse(Documento doc) {
    return new DocumentoResponse(
        doc.id(),
        doc.nomeOriginal(),
        doc.categoria(),
        doc.tipoArquivo().name(),
        doc.tamanhoBytes(),
        doc.status().name(),
        doc.mensagemErro(),
        doc.versao(),
        doc.criadoEm(),
        doc.atualizadoEm());
  }

  public record DocumentoResponse(
      UUID id,
      String nomeOriginal,
      String categoria,
      String tipoArquivo,
      long tamanhoBytes,
      String status,
      String mensagemErro,
      int versao,
      Instant criadoEm,
      Instant atualizadoEm) {}

  public record ChunkResponse(
      UUID id,
      int chunkIndex,
      Integer paginaInicio,
      Integer paginaFim,
      String secao,
      String conteudo,
      int tokenCount,
      String embeddingModelVersion) {}
}
