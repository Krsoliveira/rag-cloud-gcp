package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.application.service.AutenticacaoService;
import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.model.Usuario;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import io.github.krsoliveira.rag.infrastructure.security.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/usuarios")
public class UsuarioController {

  private final UsuarioRepositoryPort usuarioRepository;
  private final AutenticacaoService autenticacaoService;

  public UsuarioController(
      UsuarioRepositoryPort usuarioRepository, AutenticacaoService autenticacaoService) {
    this.usuarioRepository = usuarioRepository;
    this.autenticacaoService = autenticacaoService;
  }

  @GetMapping("/me")
  public PerfilResponse me(@AuthenticationPrincipal UsuarioAutenticado principal) {
    Usuario usuario =
        usuarioRepository
            .buscarPorId(principal.usuarioId())
            .orElseThrow(() ->
                new RecursoNaoEncontradoException(
                    "usuario_nao_encontrado", "Usuário não encontrado."));
    return new PerfilResponse(usuario.id(), usuario.nome(), usuario.email());
  }

  @PostMapping("/me/senha")
  public ResponseEntity<Void> alterarSenha(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @Valid @RequestBody AlterarSenhaRequest request) {
    autenticacaoService.alterarSenha(
        principal.usuarioId(), request.senhaAtual(), request.novaSenha());
    return ResponseEntity.noContent().build();
  }

  public record PerfilResponse(UUID id, String nome, String email) {}

  public record AlterarSenhaRequest(
      @NotBlank String senhaAtual, @NotBlank @Size(min = 10, max = 128) String novaSenha) {}
}
