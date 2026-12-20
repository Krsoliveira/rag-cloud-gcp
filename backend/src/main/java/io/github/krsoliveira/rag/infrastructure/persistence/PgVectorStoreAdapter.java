package io.github.krsoliveira.rag.infrastructure.persistence;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.FiltroBuscaHibrida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import java.sql.Types;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PgVectorStoreAdapter implements VectorStorePort {

  private static final int MAX_CANDIDATOS_BUSCA = 60;
  private static final String SQL_DELETE_CHUNKS =
      "DELETE FROM documento_chunks WHERE documento_id = ? AND usuario_id = ?";
  private static final String SQL_INSERT_CHUNK =
      """
      INSERT INTO documento_chunks (
          id, documento_id, usuario_id, categoria, chunk_index,
          pagina_inicio, pagina_fim, secao, conteudo, conteudo_hash,
          token_count, embedding, embedding_model_version
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS vector), ?)
      """;

  private static final String SQL_BUSCA_HIBRIDA =
      """
      WITH vetorial AS (
          SELECT
              id,
              (1.0 - (embedding <=> CAST(:queryEmbedding AS vector))) AS score_vetorial,
              ROW_NUMBER() OVER (ORDER BY embedding <=> CAST(:queryEmbedding AS vector)) AS pos
          FROM documento_chunks
          WHERE usuario_id = :usuarioId
            AND embedding_model_version = :modelVersion
            AND (:categoria IS NULL OR categoria = :categoria)
          ORDER BY embedding <=> CAST(:queryEmbedding AS vector)
          LIMIT :candidatos
      ),
      lexical AS (
          SELECT
              id,
              ts_rank_cd(busca_texto, websearch_to_tsquery('portuguese', :consulta)) AS score_lexical,
              ROW_NUMBER() OVER (
                  ORDER BY ts_rank_cd(busca_texto, websearch_to_tsquery('portuguese', :consulta)) DESC
              ) AS pos
          FROM documento_chunks
          WHERE usuario_id = :usuarioId
            AND embedding_model_version = :modelVersion
            AND (:categoria IS NULL OR categoria = :categoria)
            AND busca_texto @@ websearch_to_tsquery('portuguese', :consulta)
          ORDER BY score_lexical DESC
          LIMIT :candidatos
      ),
      combinado AS (
          SELECT
              COALESCE(v.id, l.id) AS chunk_id,
              COALESCE(v.score_vetorial, 0.0) AS score_vetorial,
              COALESCE(l.score_lexical, 0.0) AS score_lexical,
              COALESCE(1.0 / (:rrfK + v.pos), 0.0) + COALESCE(1.0 / (:rrfK + l.pos), 0.0) AS score_rrf
          FROM vetorial v
          FULL OUTER JOIN lexical l ON v.id = l.id
      )
      SELECT
          dc.id AS chunk_id,
          dc.documento_id,
          dc.categoria,
          dc.secao,
          dc.pagina_inicio,
          dc.pagina_fim,
          dc.conteudo,
          c.score_vetorial,
          c.score_lexical,
          c.score_rrf
      FROM combinado c
      JOIN documento_chunks dc ON dc.id = c.chunk_id
      WHERE dc.usuario_id = :usuarioId
      ORDER BY c.score_rrf DESC, c.score_vetorial DESC
      LIMIT :topK
      """;

  private final JdbcTemplate jdbcTemplate;
  private final JdbcClient jdbcClient;

  public PgVectorStoreAdapter(JdbcTemplate jdbcTemplate, JdbcClient jdbcClient) {
    this.jdbcTemplate = jdbcTemplate;
    this.jdbcClient = jdbcClient;
  }

  @Override
  @Transactional
  public void substituirChunksDoDocumento(
      UUID usuarioId, UUID documentoId, List<DocumentoChunk> chunks) {
    if (usuarioId == null || documentoId == null) {
      throw new ValidacaoDominioException(
          "identificador_obrigatorio", "usuarioId e documentoId são obrigatórios.");
    }
    jdbcTemplate.update(SQL_DELETE_CHUNKS, documentoId, usuarioId);
    if (chunks == null || chunks.isEmpty()) {
      return;
    }
    for (DocumentoChunk chunk : chunks) {
      if (!usuarioId.equals(chunk.usuarioId()) || !documentoId.equals(chunk.documentoId())) {
        throw new ValidacaoDominioException(
            "chunk_proprietario_divergente",
            "Todos os chunks devem pertencer ao documento e usuário informados.");
      }
    }
    jdbcTemplate.batchUpdate(
        SQL_INSERT_CHUNK,
        chunks,
        chunks.size(),
        (ps, chunk) -> {
          ps.setObject(1, chunk.id());
          ps.setObject(2, chunk.documentoId());
          ps.setObject(3, chunk.usuarioId());
          ps.setString(4, chunk.categoria());
          ps.setInt(5, chunk.chunkIndex());
          if (chunk.paginaInicio() != null) {
            ps.setInt(6, chunk.paginaInicio());
          } else {
            ps.setNull(6, Types.INTEGER);
          }
          if (chunk.paginaFim() != null) {
            ps.setInt(7, chunk.paginaFim());
          } else {
            ps.setNull(7, Types.INTEGER);
          }
          if (chunk.secao() != null) {
            ps.setString(8, chunk.secao());
          } else {
            ps.setNull(8, Types.VARCHAR);
          }
          ps.setString(9, chunk.conteudo());
          ps.setString(10, chunk.conteudoHash());
          ps.setInt(11, chunk.tokenCount());
          ps.setString(12, formatarVetor(chunk.embedding()));
          ps.setString(13, chunk.embeddingModelVersion());
        });
  }

  @Override
  @Transactional(readOnly = true)
  public List<ResultadoBuscaChunk> buscarHibrido(
      FiltroBuscaHibrida filtro, float[] queryEmbedding) {
    if (queryEmbedding == null || queryEmbedding.length == 0) {
      throw new ValidacaoDominioException(
          "embedding_obrigatorio", "O vetor de consulta é obrigatório.");
    }
    int candidatos = Math.min(Math.max(filtro.topK() * 3, filtro.topK()), MAX_CANDIDATOS_BUSCA);

    return jdbcClient
        .sql(SQL_BUSCA_HIBRIDA)
        .param("queryEmbedding", formatarVetor(queryEmbedding))
        .param("usuarioId", filtro.usuarioId())
        .param("modelVersion", filtro.embeddingModelVersion())
        .param("categoria", filtro.categoria(), Types.VARCHAR)
        .param("consulta", filtro.consultaTexto())
        .param("candidatos", candidatos)
        .param("rrfK", filtro.rrfK())
        .param("topK", filtro.topK())
        .query((rs, rowNum) ->
            new ResultadoBuscaChunk(
                rs.getObject("chunk_id", UUID.class),
                rs.getObject("documento_id", UUID.class),
                rs.getString("categoria"),
                rs.getString("secao"),
                rs.getObject("pagina_inicio", Integer.class),
                rs.getObject("pagina_fim", Integer.class),
                rs.getString("conteudo"),
                rs.getDouble("score_vetorial"),
                rs.getDouble("score_lexical"),
                rs.getDouble("score_rrf")))
        .list();
  }

  static String formatarVetor(float[] vetor) {
    StringBuilder sb = new StringBuilder(vetor.length * 8 + 2);
    sb.append('[');
    for (int i = 0; i < vetor.length; i++) {
      float v = vetor[i];
      if (!Float.isFinite(v)) {
        throw new ValidacaoDominioException(
            "embedding_valor_invalido", "Embedding não pode conter NaN ou Infinity.");
      }
      if (i > 0) {
        sb.append(',');
      }
      sb.append(String.format(Locale.ROOT, "%.6f", v));
    }
    sb.append(']');
    return sb.toString();
  }
}
