package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.application.service.AutenticacaoService;
import io.github.krsoliveira.rag.application.service.AutenticacaoService.ResultadoAutenticacao;
import io.github.krsoliveira.rag.domain.model.ParTokens;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AutenticacaoService autenticacaoService;

  public AuthController(AutenticacaoService autenticacaoService) {
    this.autenticacaoService = autenticacaoService;
  }

  @PostMapping("/registrar")
  public ResponseEntity<AuthResponse> registrar(@Valid @RequestBody RegistrarRequest request) {
    ResultadoAutenticacao resultado =
        autenticacaoService.registrar(request.email(), request.nome(), request.senha());
    return ResponseEntity.status(HttpStatus.CREATED).body(toAuthResponse(resultado));
  }

  @PostMapping("/login")
  public AuthResponse login(@Valid @RequestBody LoginRequest request) {
    return toAuthResponse(autenticacaoService.autenticar(request.email(), request.senha()));
  }

  @PostMapping("/refresh")
  public TokensResponse refresh(@Valid @RequestBody RefreshRequest request) {
    ParTokens tokens = autenticacaoService.renovar(request.refreshToken());
    return new TokensResponse(
        tokens.accessToken(), tokens.refreshToken(), tokens.expiresInSeconds());
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest request) {
    autenticacaoService.sair(request == null ? null : request.refreshToken());
    return ResponseEntity.noContent().build();
  }

  private AuthResponse toAuthResponse(ResultadoAutenticacao resultado) {
    var u = resultado.usuario();
    var t = resultado.tokens();
    return new AuthResponse(
        new UsuarioResumo(u.id(), u.nome(), u.email()),
        t.accessToken(),
        t.refreshToken(),
        t.expiresInSeconds());
  }

  public record RegistrarRequest(
      @NotBlank @Email String email,
      @NotBlank @Size(max = 120) String nome,
      @NotBlank @Size(min = 10, max = 128) String senha) {}

  public record LoginRequest(@NotBlank @Email String email, @NotBlank String senha) {}

  public record RefreshRequest(@NotBlank String refreshToken) {}

  public record UsuarioResumo(UUID id, String nome, String email) {}

  public record AuthResponse(
      UsuarioResumo usuario, String accessToken, String refreshToken, long expiresInSeconds) {}

  public record TokensResponse(String accessToken, String refreshToken, long expiresInSeconds) {}
}
