package io.github.krsoliveira.rag.infrastructure.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

  public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
  public static final String MDC_KEY = "correlationId";
  private static final int MAX_LENGTH = 64;
  private static final Pattern SAFE_CHARS = Pattern.compile("^[a-zA-Z0-9._-]+$");

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String correlationId = resolverCorrelationId(request.getHeader(HEADER_CORRELATION_ID));
    MDC.put(MDC_KEY, correlationId);
    response.setHeader(HEADER_CORRELATION_ID, correlationId);
    try {
      filterChain.doFilter(request, response);
    } finally {
      MDC.remove(MDC_KEY);
    }
  }

  private String resolverCorrelationId(String headerValue) {
    if (headerValue == null) {
      return UUID.randomUUID().toString();
    }
    String trimmed = headerValue.trim();
    if (trimmed.isEmpty()
        || trimmed.length() > MAX_LENGTH
        || !SAFE_CHARS.matcher(trimmed).matches()) {
      return UUID.randomUUID().toString();
    }
    return trimmed;
  }
}
