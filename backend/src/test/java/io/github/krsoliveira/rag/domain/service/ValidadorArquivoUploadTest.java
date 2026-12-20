package io.github.krsoliveira.rag.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.TipoArquivo;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ValidadorArquivoUploadTest {

  private final ValidadorArquivoUpload validador = new ValidadorArquivoUpload();

  @Test
  void deveValidarPdfDocxTxtEMdESanitizarPathTraversal() {
    var pdf =
        validador.validarESanitizar(
            "../../segredo/guia.pdf",
            "application/pdf",
            "%PDF-1.7\nconteudo".getBytes(StandardCharsets.UTF_8));
    assertThat(pdf.tipo()).isEqualTo(TipoArquivo.PDF);
    assertThat(pdf.nomeSanitizado()).isEqualTo("guia.pdf");
    assertThat(pdf.sha256()).hasSize(64);

    var docx =
        validador.validarESanitizar(
            "relatorio.docx",
            "application/octet-stream",
            new byte[] {0x50, 0x4B, 0x03, 0x04, 0x14, 0x00});
    assertThat(docx.tipo()).isEqualTo(TipoArquivo.DOCX);

    var md =
        validador.validarESanitizar(
            "notas.md",
            "text/markdown",
            "# Título\nConteúdo válido em UTF-8.".getBytes(StandardCharsets.UTF_8));
    assertThat(md.tipo()).isEqualTo(TipoArquivo.MD);
  }

  @Test
  void deveRejeitarPdfFalsoArquivoVazioEExtensaoInvalida() {
    assertThatThrownBy(() ->
            validador.validarESanitizar(
                "falso.pdf",
                "application/pdf",
                "texto puro disfarçado".getBytes(StandardCharsets.UTF_8)))
        .isInstanceOf(ValidacaoDominioException.class)
        .hasMessageContaining("PDF");

    assertThatThrownBy(() -> validador.validarESanitizar("vazio.txt", "text/plain", new byte[0]))
        .isInstanceOf(ValidacaoDominioException.class);

    assertThatThrownBy(() ->
            validador.validarESanitizar(
                "script.exe", "application/octet-stream", new byte[] {0x4D, 0x5A}))
        .isInstanceOf(ValidacaoDominioException.class);

    assertThatThrownBy(() ->
            validador.validarESanitizar("binario.txt", "text/plain", new byte[] {0x41, 0x00, 0x42}))
        .isInstanceOf(ValidacaoDominioException.class);
  }
}
