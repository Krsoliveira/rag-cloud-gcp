package io.github.krsoliveira.rag.infrastructure.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class ProblemDetailSecurityHandlers
    implements AuthenticationEntryPoint, AccessDeniedHandler {

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {
    escreverProblem(
        response,
        HttpStatus.UNAUTHORIZED,
        "Não autenticado",
        "Autenticação obrigatória para acessar este recurso.",
        request.getRequestURI());
  }

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    escreverProblem(
        response,
        HttpStatus.FORBIDDEN,
        "Acesso negado",
        "Você não possui permissão para acessar este recurso.",
        request.getRequestURI());
  }

  private void escreverProblem(
      HttpServletResponse response, HttpStatus status, String title, String detail, String instance)
      throws IOException {
    response.setStatus(status.value());
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response
        .getWriter()
        .write(
            """
            {"type":"about:blank","title":"%s","status":%d,"detail":"%s","instance":"%s"}
            """
                .formatted(title, status.value(), detail, instance)
                .trim());
  }
}
