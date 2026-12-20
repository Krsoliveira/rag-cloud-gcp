package io.github.krsoliveira.rag.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DocumentoDomainTest {

  private static final String HASH_VALIDO = "a".repeat(64);

  @Test
  void deveCriarDocumentoValidoERejeitarInvariantesVioladas() {
    UUID id = UuidV7.gerar();
    UUID usuarioId = UuidV7.gerar();
    Instant agora = Instant.now();

    Documento doc =
        new Documento(
            id,
            usuarioId,
            "guia.pdf",
            "estudos",
            TipoArquivo.PDF,
            1024L,
            HASH_VALIDO,
            "local://usuarios/" + usuarioId + "/guia.pdf",
            StatusDocumento.AGUARDANDO,
            null,
            1,
            agora,
            agora);

    assertThat(doc.id()).isEqualTo(id);
    assertThat(doc.status()).isEqualTo(StatusDocumento.AGUARDANDO);

    assertThatThrownBy(() ->
            new Documento(
                id,
                usuarioId,
                "guia.pdf",
                "estudos",
                TipoArquivo.PDF,
                0L,
                HASH_VALIDO,
                "local://uri",
                StatusDocumento.AGUARDANDO,
                null,
                1,
                agora,
                agora))
        .isInstanceOf(ValidacaoDominioException.class);

    assertThatThrownBy(() ->
            new Documento(
                id,
                usuarioId,
                "guia.pdf",
                "estudos",
                TipoArquivo.PDF,
                1024L,
                "curto",
                "local://uri",
                StatusDocumento.AGUARDANDO,
                null,
                1,
                agora,
                agora))
        .isInstanceOf(ValidacaoDominioException.class);
  }

  @Test
  void deveProtegerVetorEmbeddingEmDocumentoChunkERejeitarNaN() {
    UUID id = UuidV7.gerar();
    UUID docId = UuidV7.gerar();
    UUID usuarioId = UuidV7.gerar();
    float[] original = {0.5f, 0.5f};

    DocumentoChunk chunk =
        new DocumentoChunk(
            id,
            docId,
            usuarioId,
            "estudos",
            0,
            1,
            1,
            "Introdução",
            "Conteúdo de teste.",
            HASH_VALIDO,
            4,
            original,
            "modelo:2");

    original[0] = 9.0f;
    assertThat(chunk.embedding()[0]).isEqualTo(0.5f);

    assertThatThrownBy(() ->
            new DocumentoChunk(
                id,
                docId,
                usuarioId,
                "estudos",
                0,
                2,
                1,
                "Introdução",
                "Conteúdo",
                HASH_VALIDO,
                4,
                new float[] {1.0f},
                "modelo:1"))
        .isInstanceOf(ValidacaoDominioException.class);

    assertThatThrownBy(() ->
            new DocumentoChunk(
                id,
                docId,
                usuarioId,
                "estudos",
                0,
                1,
                1,
                "Introdução",
                "Conteúdo",
                HASH_VALIDO,
                4,
                new float[] {Float.NaN},
                "modelo:1"))
        .isInstanceOf(ValidacaoDominioException.class);
  }
}
