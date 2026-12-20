package io.github.krsoliveira.rag.infrastructure.security;

import io.github.krsoliveira.rag.domain.model.Usuario;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenAdapter implements TokenJwtPort {

  private static final String ISSUER = "rag-cloud-gcp";
  private static final String CLAIM_EMAIL = "email";
  private static final String CLAIM_TIPO = "typ";
  private static final String TIPO_ACCESS = "access";

  private final SecretKey secretKey;
  private final long accessTtlSegundos;

  public JwtTokenAdapter(SecurityProperties properties) {
    this.secretKey = Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8));
    this.accessTtlSegundos = properties.jwtAccessTtlSeconds();
  }

  @Override
  public String gerarAccessToken(Usuario usuario, Instant agora) {
    Instant expiracao = agora.plusSeconds(accessTtlSegundos);
    return Jwts.builder()
        .issuer(ISSUER)
        .subject(usuario.id().toString())
        .claim(CLAIM_EMAIL, usuario.email())
        .claim(CLAIM_TIPO, TIPO_ACCESS)
        .issuedAt(Date.from(agora))
        .expiration(Date.from(expiracao))
        .signWith(secretKey, Jwts.SIG.HS256)
        .compact();
  }

  @Override
  public Optional<ClaimsToken> validarAccessToken(String token, Instant agora) {
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(secretKey)
              .requireIssuer(ISSUER)
              .clock(() -> Date.from(agora))
              .build()
              .parseSignedClaims(token)
              .getPayload();

      if (!TIPO_ACCESS.equals(claims.get(CLAIM_TIPO, String.class))) {
        return Optional.empty();
      }

      UUID usuarioId = UUID.fromString(claims.getSubject());
      String email = claims.get(CLAIM_EMAIL, String.class);
      Instant emitidoEm = claims.getIssuedAt().toInstant();
      Instant expiraEm = claims.getExpiration().toInstant();
      return Optional.of(new ClaimsToken(usuarioId, email, emitidoEm, expiraEm));
    } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
      return Optional.empty();
    }
  }

  @Override
  public long accessTtlSegundos() {
    return accessTtlSegundos;
  }
}
