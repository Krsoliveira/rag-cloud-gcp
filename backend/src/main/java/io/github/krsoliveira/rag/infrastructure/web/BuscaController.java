package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.infrastructure.security.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/busca")
public class BuscaController {

  private final ConsultaHibridaService consultaHibridaService;

  public BuscaController(ConsultaHibridaService consultaHibridaService) {
    this.consultaHibridaService = consultaHibridaService;
  }

  @PostMapping
  public BuscaResponse buscar(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @Valid @RequestBody BuscaRequest request) {
    // usuarioId vem exclusivamente do JWT validado no servidor.
    List<ResultadoBuscaChunk> resultados =
        consultaHibridaService.buscar(
            principal.usuarioId(), request.pergunta(), request.categoria(), request.topK());
    return new BuscaResponse(resultados);
  }

  public record BuscaRequest(
      @NotBlank @Size(max = 1000) String pergunta,
      @Size(max = 64) String categoria,
      @Min(1) @Max(20) Integer topK) {}

  public record BuscaResponse(List<ResultadoBuscaChunk> resultados) {}
}
