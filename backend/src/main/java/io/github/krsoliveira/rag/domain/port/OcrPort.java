package io.github.krsoliveira.rag.domain.port;

import java.util.List;

public interface OcrPort {

  record PaginaExtraida(int numeroPagina, String texto) {}

  default boolean usarLayoutPdf() {
    return false;
  }

  List<PaginaExtraida> extrairTextoPdf(byte[] conteudoPdf);
}
