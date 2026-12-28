package io.github.krsoliveira.rag.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Separa a identidade do worker dos JWTs emitidos para usuários. */
public class WorkerOidcFilter extends OncePerRequestFilter {

  private static final String PREFIXO = "/api/v1/internal/";
  private final WorkerOidcVerifier verifier;

  public WorkerOidcFilter(WorkerOidcVerifier verifier) {
    this.verifier = verifier;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request
        .getRequestURI()
        .substring(request.getContextPath().length())
        .startsWith(PREFIXO);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header == null
        || !header.startsWith("Bearer ")
        || !verifier.autorizado(header.substring(7))) {
      response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
      return;
    }
    var auth =
        new UsernamePasswordAuthenticationToken(
            "worker", null, List.of(new SimpleGrantedAuthority("ROLE_WORKER")));
    SecurityContextHolder.getContext().setAuthentication(auth);
    chain.doFilter(request, response);
  }
}
