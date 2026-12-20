package io.github.krsoliveira.rag.domain.model;

import java.util.List;

public record PaginaResultado<T>(List<T> itens, int pagina, int tamanho, long total) {

  public PaginaResultado {
    itens = itens == null ? List.of() : List.copyOf(itens);
  }
}
