package io.github.krsoliveira.rag.infrastructure.gcp;

import io.github.krsoliveira.rag.domain.port.OcrPort.PaginaExtraida;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** Converte blocos do Layout Parser em texto indexável, mantendo os cabeçalhos das tabelas. */
final class DocumentAiLayoutFormatter {

  private DocumentAiLayoutFormatter() {}

  static List<PaginaExtraida> formatar(JsonNode documento, int deslocamento) {
    Map<Integer, StringBuilder> paginas = new LinkedHashMap<>();
    for (JsonNode bloco : documento.path("documentLayout").path("blocks")) {
      adicionarBloco(bloco, deslocamento, paginas);
    }
    List<PaginaExtraida> resultado = new ArrayList<>();
    paginas.forEach((pagina, texto) -> {
      if (!texto.isEmpty()) {
        resultado.add(new PaginaExtraida(pagina, texto.toString().trim()));
      }
    });
    return resultado;
  }

  private static void adicionarBloco(
      JsonNode bloco, int deslocamento, Map<Integer, StringBuilder> paginas) {
    int pagina = Math.max(1, bloco.path("pageSpan").path("pageStart").asInt(1));
    String texto = textoBloco(bloco);
    if (!texto.isBlank()) {
      paginas
          .computeIfAbsent(deslocamento + pagina, ignored -> new StringBuilder())
          .append(texto)
          .append("\n\n");
    }
  }

  private static String textoBloco(JsonNode bloco) {
    JsonNode tabela = bloco.path("tableBlock");
    if (!tabela.isMissingNode()) {
      return tabelaMarkdown(tabela);
    }
    JsonNode texto = bloco.path("textBlock");
    if (!texto.isMissingNode()) {
      String conteudo = texto.path("text").asString("").trim();
      if (!conteudo.isEmpty()) {
        return texto.path("type").asString("").startsWith("heading") ? "# " + conteudo : conteudo;
      }
      return textoFilhos(texto.path("blocks"));
    }
    JsonNode lista = bloco.path("listBlock");
    return textoFilhos(lista.path("listEntries"));
  }

  private static String textoFilhos(JsonNode filhos) {
    StringBuilder texto = new StringBuilder();
    for (JsonNode filho : filhos) {
      String parte = textoBloco(filho);
      if (parte.isBlank() && !filho.path("blocks").isMissingNode()) {
        parte = textoFilhos(filho.path("blocks"));
      }
      if (!parte.isBlank()) {
        texto.append(parte).append('\n');
      }
    }
    return texto.toString().trim();
  }

  private static String tabelaMarkdown(JsonNode tabela) {
    List<List<String>> linhas = new ArrayList<>();
    boolean mesclada = lerLinhas(tabela.path("headerRows"), linhas);
    int cabecalhos = linhas.size();
    mesclada |= lerLinhas(tabela.path("bodyRows"), linhas);
    if (linhas.isEmpty()) {
      return "";
    }
    String titulo = tabela.path("caption").asString("").trim();
    StringBuilder texto = new StringBuilder();
    if (!titulo.isEmpty()) {
      texto.append(titulo).append("\n\n");
    }
    if (mesclada || linhas.stream().map(List::size).distinct().count() > 1) {
      texto.append("Tabela com células mescladas ou linhas irregulares. Confira o original.\n");
      for (List<String> linha : linhas) {
        texto.append(String.join(" · ", linha)).append('\n');
      }
      return texto.toString().trim();
    }
    int colunas = linhas.getFirst().size();
    if (cabecalhos == 0) {
      List<String> nomes = new ArrayList<>();
      for (int i = 1; i <= colunas; i++) {
        nomes.add("Coluna " + i);
      }
      linhas.addFirst(nomes);
      cabecalhos = 1;
    }
    if (cabecalhos > 1) {
      List<String> nomes = new ArrayList<>();
      for (int coluna = 0; coluna < colunas; coluna++) {
        List<String> partes = new ArrayList<>();
        for (int linha = 0; linha < cabecalhos; linha++) {
          String parte = linhas.get(linha).get(coluna);
          if (!parte.isBlank()) {
            partes.add(parte);
          }
        }
        nomes.add(String.join(" / ", partes));
      }
      linhas.subList(0, cabecalhos).clear();
      linhas.addFirst(nomes);
      cabecalhos = 1;
    }
    for (int i = 0; i < linhas.size(); i++) {
      texto.append(linhaMarkdown(linhas.get(i))).append('\n');
      if (i == cabecalhos - 1) {
        texto.append(linhaMarkdown(java.util.Collections.nCopies(colunas, "---"))).append('\n');
      }
    }
    return texto.toString().trim();
  }

  private static boolean lerLinhas(JsonNode linhas, List<List<String>> destino) {
    boolean mesclada = false;
    for (JsonNode linha : linhas) {
      List<String> celulas = new ArrayList<>();
      for (JsonNode celula : linha.path("cells")) {
        mesclada |= celula.path("rowSpan").asInt(1) > 1 || celula.path("colSpan").asInt(1) > 1;
        celulas.add(textoFilhos(celula.path("blocks")).replace('\n', ' ').replace("|", "\\|"));
      }
      if (!celulas.isEmpty()) {
        destino.add(celulas);
      }
    }
    return mesclada;
  }

  private static String linhaMarkdown(List<String> celulas) {
    return "| " + String.join(" | ", celulas) + " |";
  }
}
