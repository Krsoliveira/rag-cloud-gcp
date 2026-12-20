package io.github.krsoliveira.rag.infrastructure.persistence;

import io.github.krsoliveira.rag.domain.model.Documento;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.domain.model.StatusDocumento;
import io.github.krsoliveira.rag.domain.model.TipoArquivo;
import io.github.krsoliveira.rag.domain.port.DocumentoRepositoryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDocumentoRepositoryAdapter implements DocumentoRepositoryPort {

  private final JdbcClient jdbcClient;

  public JdbcDocumentoRepositoryAdapter(JdbcClient jdbcClient) {
    this.jdbcClient = jdbcClient;
  }

  @Override
  public Documento salvar(Documento documento) {
    jdbcClient
        .sql(
            """
            INSERT INTO documentos (
                id, usuario_id, nome_original, categoria, tipo_arquivo,
                tamanho_bytes, sha256, storage_uri, status, mensagem_erro,
                versao, criado_em, atualizado_em
            ) VALUES (
                :id, :usuarioId, :nomeOriginal, :categoria, :tipoArquivo,
                :tamanhoBytes, :sha256, :storageUri, :status, :mensagemErro,
                :versao, :criadoEm, :atualizadoEm
            )
            """)
        .param("id", documento.id())
        .param("usuarioId", documento.usuarioId())
        .param("nomeOriginal", documento.nomeOriginal())
        .param("categoria", documento.categoria())
        .param("tipoArquivo", documento.tipoArquivo().name())
        .param("tamanhoBytes", documento.tamanhoBytes())
        .param("sha256", documento.sha256())
        .param("storageUri", documento.storageUri())
        .param("status", documento.status().name())
        .param("mensagemErro", documento.mensagemErro(), Types.VARCHAR)
        .param("versao", documento.versao())
        .param("criadoEm", Timestamp.from(documento.criadoEm()))
        .param("atualizadoEm", Timestamp.from(documento.atualizadoEm()))
        .update();
    return documento;
  }

  @Override
  public Optional<Documento> buscarPorIdEUsuario(UUID documentoId, UUID usuarioId) {
    return jdbcClient
        .sql(
            """
            SELECT id, usuario_id, nome_original, categoria, tipo_arquivo,
                   tamanho_bytes, sha256, storage_uri, status, mensagem_erro,
                   versao, criado_em, atualizado_em
            FROM documentos
            WHERE id = :id AND usuario_id = :usuarioId
            """)
        .param("id", documentoId)
        .param("usuarioId", usuarioId)
        .query(this::mapearDocumento)
        .optional();
  }

  @Override
  public Optional<Documento> buscarPorSha256EUsuario(String sha256, UUID usuarioId) {
    return jdbcClient
        .sql(
            """
            SELECT id, usuario_id, nome_original, categoria, tipo_arquivo,
                   tamanho_bytes, sha256, storage_uri, status, mensagem_erro,
                   versao, criado_em, atualizado_em
            FROM documentos
            WHERE sha256 = :sha256 AND usuario_id = :usuarioId
            """)
        .param("sha256", sha256)
        .param("usuarioId", usuarioId)
        .query(this::mapearDocumento)
        .optional();
  }

  @Override
  public PaginaResultado<Documento> listarPorUsuarioPaginado(
      UUID usuarioId, String categoria, int pagina, int tamanho) {
    long total =
        jdbcClient
            .sql(
                """
                SELECT count(*)
                FROM documentos
                WHERE usuario_id = :usuarioId
                  AND (:categoria IS NULL OR categoria = :categoria)
                """)
            .param("usuarioId", usuarioId)
            .param("categoria", categoria, Types.VARCHAR)
            .query(Long.class)
            .single();

    List<Documento> itens =
        jdbcClient
            .sql(
                """
                SELECT id, usuario_id, nome_original, categoria, tipo_arquivo,
                       tamanho_bytes, sha256, storage_uri, status, mensagem_erro,
                       versao, criado_em, atualizado_em
                FROM documentos
                WHERE usuario_id = :usuarioId
                  AND (:categoria IS NULL OR categoria = :categoria)
                ORDER BY criado_em DESC
                LIMIT :limit OFFSET :offset
                """)
            .param("usuarioId", usuarioId)
            .param("categoria", categoria, Types.VARCHAR)
            .param("limit", tamanho)
            .param("offset", (long) pagina * tamanho)
            .query(this::mapearDocumento)
            .list();

    return new PaginaResultado<>(itens, pagina, tamanho, total);
  }

  @Override
  public void atualizarStatus(
      UUID usuarioId, UUID documentoId, StatusDocumento status, String mensagemErro) {
    String msgSegura =
        (mensagemErro != null && mensagemErro.length() > 500)
            ? mensagemErro.substring(0, 500)
            : mensagemErro;
    jdbcClient
        .sql(
            """
            UPDATE documentos
            SET status = :status,
                mensagem_erro = :mensagemErro,
                atualizado_em = NOW()
            WHERE id = :id AND usuario_id = :usuarioId
            """)
        .param("id", documentoId)
        .param("usuarioId", usuarioId)
        .param("status", status.name())
        .param("mensagemErro", msgSegura, Types.VARCHAR)
        .update();
  }

  @Override
  public void removerPorIdEUsuario(UUID usuarioId, UUID documentoId) {
    jdbcClient
        .sql("DELETE FROM documentos WHERE id = :id AND usuario_id = :usuarioId")
        .param("id", documentoId)
        .param("usuarioId", usuarioId)
        .update();
  }

  @Override
  public PaginaResultado<DocumentoChunk> listarChunksPorDocumentoEUsuario(
      UUID usuarioId, UUID documentoId, int pagina, int tamanho) {
    long total =
        jdbcClient
            .sql(
                """
                SELECT count(*)
                FROM documento_chunks
                WHERE documento_id = :documentoId AND usuario_id = :usuarioId
                """)
            .param("documentoId", documentoId)
            .param("usuarioId", usuarioId)
            .query(Long.class)
            .single();

    List<DocumentoChunk> itens =
        jdbcClient
            .sql(
                """
                SELECT id, documento_id, usuario_id, categoria, chunk_index,
                       pagina_inicio, pagina_fim, secao, conteudo, conteudo_hash,
                       token_count, embedding_model_version
                FROM documento_chunks
                WHERE documento_id = :documentoId AND usuario_id = :usuarioId
                ORDER BY chunk_index ASC
                LIMIT :limit OFFSET :offset
                """)
            .param("documentoId", documentoId)
            .param("usuarioId", usuarioId)
            .param("limit", tamanho)
            .param("offset", (long) pagina * tamanho)
            .query((rs, rowNum) ->
                new DocumentoChunk(
                    rs.getObject("id", UUID.class),
                    rs.getObject("documento_id", UUID.class),
                    rs.getObject("usuario_id", UUID.class),
                    rs.getString("categoria"),
                    rs.getInt("chunk_index"),
                    rs.getObject("pagina_inicio", Integer.class),
                    rs.getObject("pagina_fim", Integer.class),
                    rs.getString("secao"),
                    rs.getString("conteudo"),
                    rs.getString("conteudo_hash"),
                    rs.getInt("token_count"),
                    new float[] {0.0f},
                    rs.getString("embedding_model_version")))
            .list();

    return new PaginaResultado<>(itens, pagina, tamanho, total);
  }

  private Documento mapearDocumento(ResultSet rs, int rowNum) throws SQLException {
    return new Documento(
        rs.getObject("id", UUID.class),
        rs.getObject("usuario_id", UUID.class),
        rs.getString("nome_original"),
        rs.getString("categoria"),
        TipoArquivo.valueOf(rs.getString("tipo_arquivo")),
        rs.getLong("tamanho_bytes"),
        rs.getString("sha256"),
        rs.getString("storage_uri"),
        StatusDocumento.valueOf(rs.getString("status")),
        rs.getString("mensagem_erro"),
        rs.getInt("versao"),
        rs.getTimestamp("criado_em").toInstant(),
        rs.getTimestamp("atualizado_em").toInstant());
  }
}
