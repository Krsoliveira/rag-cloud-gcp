package io.github.krsoliveira.rag.infrastructure.persistence;

import io.github.krsoliveira.rag.domain.model.Usuario;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUsuarioRepositoryAdapter implements UsuarioRepositoryPort {

  private final JdbcClient jdbcClient;

  public JdbcUsuarioRepositoryAdapter(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  @Override
  public Usuario salvar(Usuario usuario) {
    jdbcClient
        .sql(
            """
            INSERT INTO usuarios (id, email, nome, senha_hash, ativo, senha_alterada_em, criado_em, atualizado_em)
            VALUES (:id, :email, :nome, :senhaHash, :ativo, :senhaAlteradaEm, :criadoEm, :atualizadoEm)
            """)
        .param("id", usuario.id())
        .param("email", usuario.email())
        .param("nome", usuario.nome())
        .param("senhaHash", usuario.senhaHash())
        .param("ativo", usuario.ativo())
        .param("senhaAlteradaEm", toTimestamp(usuario.senhaAlteradaEm()))
        .param("criadoEm", toTimestamp(usuario.criadoEm()))
        .param("atualizadoEm", toTimestamp(usuario.atualizadoEm()))
        .update();
    return usuario;
  }

  @Override
  public Optional<Usuario> buscarPorEmail(String emailNormalizado) {
    return jdbcClient
        .sql(
            """
            SELECT id, email, nome, senha_hash, ativo, senha_alterada_em, criado_em, atualizado_em
            FROM usuarios
            WHERE email = :email
            """)
        .param("email", emailNormalizado)
        .query(this::mapear)
        .optional();
  }

  @Override
  public Optional<Usuario> buscarPorId(UUID usuarioId) {
    return jdbcClient
        .sql(
            """
            SELECT id, email, nome, senha_hash, ativo, senha_alterada_em, criado_em, atualizado_em
            FROM usuarios
            WHERE id = :id
            """)
        .param("id", usuarioId)
        .query(this::mapear)
        .optional();
  }

  @Override
  public void atualizarSenhaHash(UUID usuarioId, String novoHash, Instant senhaAlteradaEm) {
    jdbcClient
        .sql(
            """
            UPDATE usuarios
            SET senha_hash = :novoHash,
                senha_alterada_em = :senhaAlteradaEm,
                atualizado_em = :senhaAlteradaEm
            WHERE id = :id
            """)
        .param("id", usuarioId)
        .param("novoHash", novoHash)
        .param("senhaAlteradaEm", toTimestamp(senhaAlteradaEm))
        .update();
  }

  private Usuario mapear(ResultSet rs, int rowNum) throws SQLException {
    return new Usuario(
        rs.getObject("id", UUID.class),
        rs.getString("email"),
        rs.getString("nome"),
        rs.getString("senha_hash"),
        rs.getBoolean("ativo"),
        toInstant(rs.getTimestamp("senha_alterada_em")),
        toInstant(rs.getTimestamp("criado_em")),
        toInstant(rs.getTimestamp("atualizado_em")));
  }

  private Timestamp toTimestamp(Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }

  private Instant toInstant(Timestamp ts) {
    return ts == null ? null : ts.toInstant();
  }
}
