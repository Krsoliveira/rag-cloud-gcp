package io.github.krsoliveira.rag.infrastructure.persistence;

import io.github.krsoliveira.rag.domain.model.RefreshToken;
import io.github.krsoliveira.rag.domain.port.RefreshTokenRepositoryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRefreshTokenRepositoryAdapter implements RefreshTokenRepositoryPort {

  private final JdbcClient jdbcClient;

  public JdbcRefreshTokenRepositoryAdapter(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  @Override
  public void salvar(RefreshToken refreshToken) {
    jdbcClient
        .sql(
            """
            INSERT INTO refresh_tokens (id, usuario_id, token_hash, expira_em, revogado_em, criado_em)
            VALUES (:id, :usuarioId, :tokenHash, :expiraEm, :revogadoEm, :criadoEm)
            """)
        .param("id", refreshToken.id())
        .param("usuarioId", refreshToken.usuarioId())
        .param("tokenHash", refreshToken.tokenHash())
        .param("expiraEm", Timestamp.from(refreshToken.expiraEm()))
        .param(
            "revogadoEm",
            refreshToken.revogadoEm() == null ? null : Timestamp.from(refreshToken.revogadoEm()))
        .param("criadoEm", Timestamp.from(refreshToken.criadoEm()))
        .update();
  }

  @Override
  public Optional<RefreshToken> buscarPorHash(String tokenHash) {
    return jdbcClient
        .sql(
            """
            SELECT id, usuario_id, token_hash, expira_em, revogado_em, criado_em
            FROM refresh_tokens
            WHERE token_hash = :tokenHash
            """)
        .param("tokenHash", tokenHash)
        .query(this::mapear)
        .optional();
  }

  @Override
  public boolean revogarPorId(UUID tokenId, Instant revogadoEm) {
    return jdbcClient
            .sql(
                """
                UPDATE refresh_tokens
                SET revogado_em = :revogadoEm
                WHERE id = :id AND revogado_em IS NULL
                """)
            .param("id", tokenId)
            .param("revogadoEm", Timestamp.from(revogadoEm))
            .update()
        == 1;
  }

  @Override
  public void revogarTodosDoUsuario(UUID usuarioId, Instant revogadoEm) {
    jdbcClient
        .sql(
            """
            UPDATE refresh_tokens
            SET revogado_em = :revogadoEm
            WHERE usuario_id = :usuarioId AND revogado_em IS NULL
            """)
        .param("usuarioId", usuarioId)
        .param("revogadoEm", Timestamp.from(revogadoEm))
        .update();
  }

  private RefreshToken mapear(ResultSet rs, int rowNum) throws SQLException {
    Timestamp revogadoTs = rs.getTimestamp("revogado_em");
    return new RefreshToken(
        rs.getObject("id", UUID.class),
        rs.getObject("usuario_id", UUID.class),
        rs.getString("token_hash"),
        rs.getTimestamp("expira_em").toInstant(),
        revogadoTs == null ? null : revogadoTs.toInstant(),
        rs.getTimestamp("criado_em").toInstant());
  }
}
