package io.github.krsoliveira.rag.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.domain.model.Usuario;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtTokenAdapterTest {
  private static final String MATERIAL_TESTE = "a".repeat(64);
  private static final Instant AGORA = Instant.parse("2026-01-01T12:00:00Z");
  private final JwtTokenAdapter adapter =
      new JwtTokenAdapter(new SecurityProperties(MATERIAL_TESTE, 900, 3600, List.of(), 20));

  @Test
  void aceitaTokenHs256EmitidoPelaAplicacao() {
    Usuario usuario =
        new Usuario(
            UUID.randomUUID(), "demo@example.com", "Demo", "hash", true, AGORA, AGORA, AGORA);
    String token = adapter.gerarAccessToken(usuario, AGORA);
    assertThat(adapter.validarAccessToken(token, AGORA)).isPresent();
    assertThat(adapter.validarAccessToken(token, AGORA.plusSeconds(901))).isEmpty();
  }

  @Test
  void rejeitaTokensMalformadosCriptografadosComprimidosOuOutroAlgoritmo() {
    var key = Keys.hmacShaKeyFor(MATERIAL_TESTE.getBytes(StandardCharsets.UTF_8));
    var builder =
        Jwts.builder()
            .issuer("rag-cloud-gcp")
            .subject(UUID.randomUUID().toString())
            .claim("email", "demo@example.com")
            .claim("typ", "access")
            .issuedAt(Date.from(AGORA))
            .expiration(Date.from(AGORA.plusSeconds(900)));
    String comprimido = builder.compressWith(Jwts.ZIP.DEF).signWith(key, Jwts.SIG.HS256).compact();
    String outroAlgoritmo =
        Jwts.builder()
            .issuer("rag-cloud-gcp")
            .subject(UUID.randomUUID().toString())
            .claim("email", "demo@example.com")
            .claim("typ", "access")
            .issuedAt(Date.from(AGORA))
            .expiration(Date.from(AGORA.plusSeconds(900)))
            .signWith(key, Jwts.SIG.HS384)
            .compact();
    for (String token : List.of("invalido", "a.b.c.d.e", comprimido, outroAlgoritmo)) {
      assertThat(adapter.validarAccessToken(token, AGORA)).isEmpty();
    }
    assertThat(adapter.validarAccessToken(null, AGORA)).isEmpty();
  }
}
