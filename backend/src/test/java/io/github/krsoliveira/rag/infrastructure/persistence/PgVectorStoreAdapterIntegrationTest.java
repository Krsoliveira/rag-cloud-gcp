package io.github.krsoliveira.rag.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.FiltroBuscaHibrida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class PgVectorStoreAdapterIntegrationTest extends AbstractPgVectorIntegrationTest {

  private static final int DIM = 768;
  private static final String MODEL_VERSION = "gemini-embedding-001:768";

  @Autowired private PgVectorStoreAdapter vectorStore;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void deveAplicarSchemaFlywayComExtensaoVectorEIndicesHnswEGin() {
    Integer extensao =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM pg_extension WHERE extname = 'vector'", Integer.class);
    Integer indices =
        jdbcTemplate.queryForObject(
            """
            SELECT count(*) FROM pg_indexes
            WHERE tablename = 'documento_chunks'
              AND indexname IN (
                  'idx_documento_chunks_embedding_hnsw',
                  'idx_documento_chunks_busca_texto_gin'
              )
            """,
            Integer.class);

    assertThat(extensao).isEqualTo(1);
    assertThat(indices).isEqualTo(2);
  }

  @Test
  void deveGarantirIsolamentoMultiusuarioEBuscaHibridaRrfECascata() {
    UUID usuarioA = criarUsuario("alice-" + UuidV7.gerar() + "@exemplo.test", "Alice");
    UUID usuarioB = criarUsuario("bruno-" + UuidV7.gerar() + "@exemplo.test", "Bruno");
    UUID docA = criarDocumento(usuarioA, "guia-cloud.pdf", "estudos");
    UUID docB = criarDocumento(usuarioB, "notas-pessoais.md", "pessoal");

    float[] vetorKubernetes = vetorUnitario(0);
    float[] vetorReceita = vetorUnitario(1);

    DocumentoChunk chunkA1 =
        criarChunk(
            docA,
            usuarioA,
            "estudos",
            0,
            "Cloud Run",
            "Deploy escalável com containers stateless e Workload Identity Federation.",
            vetorKubernetes,
            MODEL_VERSION);
    DocumentoChunk chunkA2 =
        criarChunk(
            docA,
            usuarioA,
            "estudos",
            1,
            "Culinária",
            "Receita de pão caseiro com fermentação natural.",
            vetorReceita,
            MODEL_VERSION);
    DocumentoChunk chunkB1 =
        criarChunk(
            docB,
            usuarioB,
            "pessoal",
            0,
            "Anotações",
            "Anotação privada do Bruno com o mesmo vetor semântico.",
            vetorKubernetes,
            MODEL_VERSION);

    vectorStore.substituirChunksDoDocumento(usuarioA, docA, List.of(chunkA1, chunkA2));
    vectorStore.substituirChunksDoDocumento(usuarioB, docB, List.of(chunkB1));

    // Isolamento multiusuário: Bruno não enxerga chunks de Alice mesmo com vetor e termo idênticos.
    List<ResultadoBuscaChunk> buscaBruno =
        vectorStore.buscarHibrido(
            new FiltroBuscaHibrida(
                usuarioB, "Workload Identity Federation", null, 5, MODEL_VERSION, 60),
            vetorKubernetes);
    assertThat(buscaBruno).hasSize(1);
    assertThat(buscaBruno.getFirst().chunkId()).isEqualTo(chunkB1.id());

    // Busca híbrida para Alice combina match vetorial e lexical em primeiro lugar.
    List<ResultadoBuscaChunk> buscaAlice =
        vectorStore.buscarHibrido(
            new FiltroBuscaHibrida(
                usuarioA, "Workload Identity Federation", "estudos", 5, MODEL_VERSION, 60),
            vetorKubernetes);
    assertThat(buscaAlice).hasSize(2);
    assertThat(buscaAlice.getFirst().chunkId()).isEqualTo(chunkA1.id());
    assertThat(buscaAlice.getFirst().scoreLexical()).isGreaterThan(0.0);

    // Versão de modelo divergente não mistura vetores.
    List<ResultadoBuscaChunk> outraVersao =
        vectorStore.buscarHibrido(
            new FiltroBuscaHibrida(usuarioA, "Workload", "estudos", 5, "outro-modelo:768", 60),
            vetorKubernetes);
    assertThat(outraVersao).isEmpty();

    // Substituição idempotente: reindexar remove chunks anteriores sem duplicar.
    DocumentoChunk chunkASubstituto =
        criarChunk(
            docA,
            usuarioA,
            "estudos",
            0,
            "Cloud Run v2",
            "Conteúdo atualizado após reindexação.",
            vetorKubernetes,
            MODEL_VERSION);
    vectorStore.substituirChunksDoDocumento(usuarioA, docA, List.of(chunkASubstituto));
    Integer totalA =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM documento_chunks WHERE documento_id = ?", Integer.class, docA);
    assertThat(totalA).isEqualTo(1);

    // Deleção do documento remove chunks em cascata.
    jdbcTemplate.update("DELETE FROM documentos WHERE id = ?", docA);
    Integer aposDelete =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM documento_chunks WHERE documento_id = ?", Integer.class, docA);
    assertThat(aposDelete).isZero();
  }

  private UUID criarUsuario(String email, String nome) {
    UUID id = UuidV7.gerar();
    jdbcTemplate.update(
        "INSERT INTO usuarios (id, email, nome, senha_hash) VALUES (?, ?, ?, ?)",
        id,
        email,
        nome,
        "hash-ficticio");
    return id;
  }

  private UUID criarDocumento(UUID usuarioId, String nome, String categoria) {
    UUID id = UuidV7.gerar();
    jdbcTemplate.update(
        """
        INSERT INTO documentos (
            id, usuario_id, nome_original, categoria, tipo_arquivo,
            tamanho_bytes, sha256, storage_uri, status
        ) VALUES (?, ?, ?, ?, 'PDF', 1024, ?, ?, 'INDEXADO')
        """,
        id,
        usuarioId,
        nome,
        categoria,
        sha256(id.toString()),
        "local://" + usuarioId + "/" + id + "/" + nome);
    return id;
  }

  private DocumentoChunk criarChunk(
      UUID documentoId,
      UUID usuarioId,
      String categoria,
      int index,
      String secao,
      String conteudo,
      float[] embedding,
      String modelVersion) {
    return new DocumentoChunk(
        UuidV7.gerar(),
        documentoId,
        usuarioId,
        categoria,
        index,
        1,
        1,
        secao,
        conteudo,
        sha256(conteudo),
        16,
        embedding,
        modelVersion);
  }

  private float[] vetorUnitario(int indice) {
    float[] vetor = new float[DIM];
    vetor[indice] = 1.0f;
    return vetor;
  }

  private String sha256(String valor) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
