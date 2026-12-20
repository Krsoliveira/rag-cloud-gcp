package io.github.krsoliveira.rag.domain.port;

import java.util.List;

public interface OcrPort {

  record PaginaExtraida(int numeroPagina, String texto) {}

  List<PaginaExtraida> extrairTextoPdf(byte[] conteudoPdf);
}
