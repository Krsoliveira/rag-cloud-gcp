package io.github.krsoliveira.rag.domain.service;

import java.util.ArrayList;
import java.util.List;

/** Acrescenta relações entre cabeçalhos e células ao texto usado para embeddings. */
public final class ContextualizadorTabela {

  private ContextualizadorTabela() {}

  public static String enriquecer(String conteudo) {
    String[] linhas = conteudo.split("\\R");
    StringBuilder contexto = new StringBuilder();
    for (int i = 0; i + 2 < linhas.length; i++) {
      List<String> cabecalho = celulas(linhas[i]);
      List<String> separador = celulas(linhas[i + 1]);
      if (cabecalho.size() < 2
          || separador.size() != cabecalho.size()
          || !separador.stream().allMatch(c -> c.matches(":?-{3,}:?"))) {
        continue;
      }
      int j = i + 2;
      for (; j < linhas.length; j++) {
        List<String> linha = celulas(linhas[j]);
        if (linha.size() != cabecalho.size()) {
          break;
        }
        for (int coluna = 0; coluna < linha.size(); coluna++) {
          if (coluna > 0) {
            contexto.append("; ");
          }
          contexto.append(cabecalho.get(coluna)).append(": ").append(linha.get(coluna));
        }
        contexto.append('\n');
      }
      i = j - 1;
    }
    return contexto.isEmpty() ? conteudo : conteudo + "\n\nLinhas da tabela:\n" + contexto;
  }

  private static List<String> celulas(String linha) {
    String texto = linha.trim();
    if (!texto.startsWith("|") || !texto.endsWith("|")) {
      return List.of();
    }
    List<String> resultado = new ArrayList<>();
    for (String celula : texto.substring(1, texto.length() - 1).split("(?<!\\\\)\\|", -1)) {
      resultado.add(celula.trim().replace("\\|", "|"));
    }
    return resultado;
  }
}
