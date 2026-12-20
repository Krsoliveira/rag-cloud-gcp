package io.github.krsoliveira.rag.infrastructure.security;

import io.github.krsoliveira.rag.domain.model.Usuario;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort.ClaimsToken;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Instanciado manualmente no SecurityConfig (sem @Component) para evitar registro duplo no
 * container de servlets.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final String PREFIXO_BEARER = "Bearer ";

  private final TokenJwtPort tokenJwtPort;
  private final UsuarioRepositoryPort usuarioRepository;
  private final Clock clock;

  public JwtAuthenticationFilter(
      TokenJwtPort tokenJwtPort, UsuarioRepositoryPort usuarioRepository, Clock clock) {
    this.tokenJwtPort = tokenJwtPort;
    this.usuarioRepository = usuarioRepository;
    this.clock = clock;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header == null || !header.startsWith(PREFIXO_BEARER)) {
      filterChain.doFilter(request, response);
      return;
    }

    String token = header.substring(PREFIXO_BEARER.length()).trim();
    Optional<ClaimsToken> claimsOpt = tokenJwtPort.validarAccessToken(token, clock.instant());
    if (claimsOpt.isPresent()) {
      ClaimsToken claims = claimsOpt.get();
      usuarioRepository
          .buscarPorId(claims.usuarioId())
          .filter(usuario -> podeAutenticar(usuario, claims))
          .ifPresent(this::definirContexto);
    }

    filterChain.doFilter(request, response);
  }

  private boolean podeAutenticar(Usuario usuario, ClaimsToken claims) {
    if (!usuario.ativo()) {
      return false;
    }
    if (usuario.senhaAlteradaEm() == null) {
      return true;
    }
    // O campo iat do JWT tem precisão de segundos; truncar evita falso bloqueio após login
    // imediato.
    return !claims.emitidoEm().isBefore(usuario.senhaAlteradaEm().truncatedTo(ChronoUnit.SECONDS));
  }

  private void definirContexto(Usuario usuario) {
    UsuarioAutenticado principal = new UsuarioAutenticado(usuario.id(), usuario.email());
    UsernamePasswordAuthenticationToken auth =
        new UsernamePasswordAuthenticationToken(
            principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    SecurityContextHolder.getContext().setAuthentication(auth);
  }
}
