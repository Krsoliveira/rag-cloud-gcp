package io.github.krsoliveira.rag.infrastructure.persistence;

import io.github.krsoliveira.rag.domain.model.Conversa;
import io.github.krsoliveira.rag.domain.model.MensagemConversa;
import io.github.krsoliveira.rag.domain.model.MensagemConversa.CitacaoPersistida;
import io.github.krsoliveira.rag.domain.model.MensagemConversa.PapelMensagem;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.domain.port.ConversaRepositoryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class JdbcConversaRepositoryAdapter implements ConversaRepositoryPort {

  private final JdbcClient jdbcClient;
  private final ObjectMapper objectMapper;

  public JdbcConversaRepositoryAdapter(JdbcClient jdbcClient, ObjectMapper objectMapper) {
    this.jdbcClient = jdbcClient;
    this.objectMapper = objectMapper;
  }

  @Override
  public Conversa criar(Conversa conversa) {
    jdbcClient
        .sql(
            """
            INSERT INTO conversas (id, usuario_id, titulo, criado_em, atualizado_em)
            VALUES (:id, :usuarioId, :titulo, :criadoEm, :atualizadoEm)
            """)
        .param("id", conversa.id())
        .param("usuarioId", conversa.usuarioId())
        .param("titulo", conversa.titulo())
        .param("criadoEm", Timestamp.from(conversa.criadoEm()))
        .param("atualizadoEm", Timestamp.from(conversa.atualizadoEm()))
        .update();
    return conversa;
  }

  @Override
  public Optional<Conversa> buscarPorIdEUsuario(UUID conversaId, UUID usuarioId) {
    return jdbcClient
        .sql(
            """
            SELECT id, usuario_id, titulo, criado_em, atualizado_em
            FROM conversas
            WHERE id = :id AND usuario_id = :usuarioId
            """)
        .param("id", conversaId)
        .param("usuarioId", usuarioId)
        .query(this::mapearConversa)
        .optional();
  }

  @Override
  public PaginaResultado<Conversa> listarPorUsuarioPaginado(
      UUID usuarioId, int pagina, int tamanho) {
    long total =
        jdbcClient
            .sql("SELECT count(*) FROM conversas WHERE usuario_id = :usuarioId")
            .param("usuarioId", usuarioId)
            .query(Long.class)
            .single();

    List<Conversa> itens =
        jdbcClient
            .sql(
                """
                SELECT id, usuario_id, titulo, criado_em, atualizado_em
                FROM conversas
                WHERE usuario_id = :usuarioId
                ORDER BY atualizado_em DESC
                LIMIT :limit OFFSET :offset
                """)
            .param("usuarioId", usuarioId)
            .param("limit", tamanho)
            .param("offset", (long) pagina * tamanho)
            .query(this::mapearConversa)
            .list();

    return new PaginaResultado<>(itens, pagina, tamanho, total);
  }

  @Override
  public MensagemConversa salvarMensagem(MensagemConversa mensagem) {
    String citacoesJson = serializarCitacoes(mensagem.citacoes());
    jdbcClient
        .sql(
            """
            INSERT INTO mensagens (id, conversa_id, usuario_id, papel, conteudo, citacoes_json, criado_em)
            VALUES (:id, :conversaId, :usuarioId, :papel, :conteudo, CAST(:citacoesJson AS jsonb), :criadoEm)
            """)
        .param("id", mensagem.id())
        .param("conversaId", mensagem.conversaId())
        .param("usuarioId", mensagem.usuarioId())
        .param("papel", mensagem.papel().name())
        .param("conteudo", mensagem.conteudo())
        .param("citacoesJson", citacoesJson)
        .param("criadoEm", Timestamp.from(mensagem.criadoEm()))
        .update();

    jdbcClient
        .sql(
            "UPDATE conversas SET atualizado_em = :agora WHERE id = :id AND usuario_id = :usuarioId")
        .param("agora", Timestamp.from(mensagem.criadoEm()))
        .param("id", mensagem.conversaId())
        .param("usuarioId", mensagem.usuarioId())
        .update();
    return mensagem;
  }

  @Override
  public List<MensagemConversa> listarMensagensPorConversaEUsuario(
      UUID usuarioId, UUID conversaId, int limite) {
    return jdbcClient
        .sql(
            """
            SELECT id, conversa_id, usuario_id, papel, conteudo, citacoes_json::text AS citacoes_txt, criado_em
            FROM mensagens
            WHERE conversa_id = :conversaId AND usuario_id = :usuarioId
            ORDER BY criado_em ASC
            LIMIT :limite
            """)
        .param("conversaId", conversaId)
        .param("usuarioId", usuarioId)
        .param("limite", limite)
        .query(this::mapearMensagem)
        .list();
  }

  private Conversa mapearConversa(ResultSet rs, int rowNum) throws SQLException {
    return new Conversa(
        rs.getObject("id", UUID.class),
        rs.getObject("usuario_id", UUID.class),
        rs.getString("titulo"),
        rs.getTimestamp("criado_em").toInstant(),
        rs.getTimestamp("atualizado_em").toInstant());
  }

  private MensagemConversa mapearMensagem(ResultSet rs, int rowNum) throws SQLException {
    return new MensagemConversa(
        rs.getObject("id", UUID.class),
        rs.getObject("conversa_id", UUID.class),
        rs.getObject("usuario_id", UUID.class),
        PapelMensagem.valueOf(rs.getString("papel")),
        rs.getString("conteudo"),
        desserializarCitacoes(rs.getString("citacoes_txt")),
        rs.getTimestamp("criado_em").toInstant());
  }

  private String serializarCitacoes(List<CitacaoPersistida> citacoes) {
    if (citacoes == null || citacoes.isEmpty()) {
      return "[]";
    }
    return objectMapper.writeValueAsString(citacoes);
  }

  private List<CitacaoPersistida> desserializarCitacoes(String json) {
    if (json == null || json.isBlank() || "[]".equals(json.trim())) {
      return List.of();
    }
    CitacaoPersistida[] array = objectMapper.readValue(json, CitacaoPersistida[].class);
    return array == null ? List.of() : Arrays.asList(array);
  }
}
