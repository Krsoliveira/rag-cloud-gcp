package io.github.krsoliveira.rag.infrastructure.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rate limiter por IP (getRemoteAddr) para rotas de autenticação. Registrado após o CorsFilter no
 * SecurityFilterChain para preservar cabeçalhos CORS nas respostas 429.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

  private static final int MAX_BUCKETS = 10_000;
  private static final Set<String> ROTAS_LIMITADAS =
      Set.of("/api/v1/auth/login", "/api/v1/auth/registrar", "/api/v1/auth/refresh");

  private final int limitePorMinuto;
  private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

  public AuthRateLimitFilter(int limitePorMinuto) {
    this.limitePorMinuto = limitePorMinuto;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (!"POST".equalsIgnoreCase(request.getMethod())
        || !ROTAS_LIMITADAS.contains(request.getRequestURI())) {
      filterChain.doFilter(request, response);
      return;
    }

    // Nunca usar X-Forwarded-For diretamente (cabeçalho forjável pelo cliente).
    String ip = request.getRemoteAddr();
    evictSeNecessario();
    Bucket bucket = buckets.computeIfAbsent(ip, k -> criarBucket());

    ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
    if (probe.isConsumed()) {
      filterChain.doFilter(request, response);
      return;
    }

    long segundosEspera =
        Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
    response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(segundosEspera));
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response
        .getWriter()
        .write(
            """
            {"type":"about:blank","title":"Muitas requisições","status":429,"detail":"Limite de tentativas excedido. Aguarde antes de tentar novamente.","instance":"%s"}
            """
                .formatted(request.getRequestURI())
                .trim());
  }

  private Bucket criarBucket() {
    Bandwidth limit =
        Bandwidth.builder()
            .capacity(limitePorMinuto)
            .refillGreedy(limitePorMinuto, Duration.ofMinutes(1))
            .build();
    return Bucket.builder().addLimit(limit).build();
  }

  private void evictSeNecessario() {
    if (buckets.size() > MAX_BUCKETS) {
      buckets
          .entrySet()
          .removeIf(entry -> entry.getValue().getAvailableTokens() >= limitePorMinuto);
      if (buckets.size() > MAX_BUCKETS) {
        buckets.clear();
      }
    }
  }
}
