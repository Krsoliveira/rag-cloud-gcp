package io.github.krsoliveira.rag.domain.service;

import io.github.krsoliveira.rag.domain.model.MensagemConversa.CitacaoPersistida;
import io.github.krsoliveira.rag.domain.model.ResultadoBuscaChunk;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Calcula operações explícitas entre duas linhas identificadas de uma tabela Markdown. */
public final class CalculadoraTabela {

  private static final Pattern PERGUNTA =
      Pattern.compile(
          "^(?:qual (?:foi|é) (?:o |a )?)?(crescimento percentual|variação percentual|diferença|soma|média)"
              + " (?:de|entre) (.+?) (?:para|e) (.+?) (?:na|da) coluna (.+?)\\??$",
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  private static final Pattern NUMERO =
      Pattern.compile("^(R\\$\\s*)?(-?(?:\\d{1,3}(?:\\.\\d{3})+|\\d+)(?:,\\d+)?)(\\s*%)?$");
  private static final Pattern SEPARADOR = Pattern.compile(":?-{3,}:?");
  private static final int CASAS_DIVISAO = 8;

  private CalculadoraTabela() {}

  public record Calculo(String resposta, CitacaoPersistida citacao) {}

  private record Valor(BigDecimal numero, String unidade) {}

  public static boolean reconhece(String pergunta) {
    return pergunta != null && PERGUNTA.matcher(pergunta.trim()).matches();
  }

  public static Optional<Calculo> calcular(String pergunta, List<ResultadoBuscaChunk> chunks) {
    if (pergunta == null || chunks == null) {
      return Optional.empty();
    }
    Matcher pedido = PERGUNTA.matcher(pergunta.trim());
    if (!pedido.matches()) {
      return Optional.empty();
    }
    List<Calculo> candidatos = new ArrayList<>();
    for (ResultadoBuscaChunk chunk : chunks) {
      buscarTabelas(chunk, pedido, candidatos);
    }
    return candidatos.size() == 1 ? Optional.of(candidatos.getFirst()) : Optional.empty();
  }

  private static void buscarTabelas(
      ResultadoBuscaChunk chunk, Matcher pedido, List<Calculo> candidatos) {
    String[] linhas = chunk.conteudo().split("\\R");
    for (int i = 0; i + 2 < linhas.length; i++) {
      List<String> cabecalho = celulas(linhas[i]);
      List<String> separador = celulas(linhas[i + 1]);
      if (cabecalho.size() < 2
          || separador.size() != cabecalho.size()
          || !separador.stream().allMatch(c -> SEPARADOR.matcher(c).matches())) {
        continue;
      }
      int coluna = colunaUnica(cabecalho, pedido.group(4));
      int fim = i + 2;
      while (fim < linhas.length && !celulas(linhas[fim]).isEmpty()) {
        fim++;
      }
      if (coluna > 0) {
        calcularTabela(chunk, pedido, candidatos, linhas, i, fim, coluna, cabecalho.size());
      }
      i = fim - 1;
    }
  }

  private static void calcularTabela(
      ResultadoBuscaChunk chunk,
      Matcher pedido,
      List<Calculo> candidatos,
      String[] linhas,
      int inicio,
      int fim,
      int coluna,
      int largura) {
    List<Integer> primeira = new ArrayList<>();
    List<Integer> segunda = new ArrayList<>();
    for (int i = inicio + 2; i < fim; i++) {
      List<String> celulas = celulas(linhas[i]);
      if (celulas.size() != largura) {
        return;
      }
      if (normalizar(celulas.getFirst()).equals(normalizar(pedido.group(2)))) {
        primeira.add(i);
      }
      if (normalizar(celulas.getFirst()).equals(normalizar(pedido.group(3)))) {
        segunda.add(i);
      }
    }
    if (primeira.size() != 1 || segunda.size() != 1 || primeira.equals(segunda)) {
      return;
    }
    Valor a = valor(celulas(linhas[primeira.getFirst()]).get(coluna));
    Valor b = valor(celulas(linhas[segunda.getFirst()]).get(coluna));
    if (a == null || b == null || !a.unidade().equals(b.unidade())) {
      return;
    }
    String operacao = normalizar(pedido.group(1));
    BigDecimal resultado;
    String unidade = a.unidade();
    switch (operacao) {
      case "crescimento percentual", "variacao percentual" -> {
        if (a.numero().signum() <= 0) {
          return;
        }
        resultado =
            b.numero()
                .subtract(a.numero())
                .multiply(BigDecimal.valueOf(100))
                .divide(a.numero(), CASAS_DIVISAO, RoundingMode.HALF_UP);
        unidade = "%";
      }
      case "diferenca" -> resultado = b.numero().subtract(a.numero());
      case "soma" -> resultado = a.numero().add(b.numero());
      case "media" -> resultado = a.numero().add(b.numero()).divide(BigDecimal.valueOf(2));
      default -> {
        return;
      }
    }
    String valorA = formatar(a.numero());
    String valorB = formatar(b.numero());
    String resposta =
        "Na coluna "
            + pedido.group(4)
            + ", os valores são "
            + valorA
            + " e "
            + valorB
            + ". O resultado de "
            + pedido.group(1)
            + " é "
            + formatar(resultado)
            + (unidade.isEmpty() ? "" : " " + unidade)
            + ".";
    String trecho =
        String.join(
            "\n",
            linhas[inicio],
            linhas[inicio + 1],
            linhas[primeira.getFirst()],
            linhas[segunda.getFirst()]);
    candidatos.add(
        new Calculo(
            resposta,
            new CitacaoPersistida(
                chunk.chunkId(),
                chunk.documentoId(),
                chunk.secao(),
                chunk.paginaInicio(),
                chunk.paginaFim(),
                trecho)));
  }

  private static int colunaUnica(List<String> cabecalho, String nome) {
    int indice = -1;
    for (int i = 0; i < cabecalho.size(); i++) {
      if (normalizar(cabecalho.get(i)).equals(normalizar(nome))) {
        if (indice >= 0) {
          return -1;
        }
        indice = i;
      }
    }
    return indice;
  }

  private static List<String> celulas(String linha) {
    String texto = linha.trim();
    if (!texto.startsWith("|") || !texto.endsWith("|")) {
      return List.of();
    }
    String[] partes = texto.substring(1, texto.length() - 1).split("(?<!\\\\)\\|", -1);
    List<String> celulas = new ArrayList<>();
    for (String parte : partes) {
      celulas.add(parte.trim().replace("\\|", "|"));
    }
    return celulas;
  }

  private static Valor valor(String texto) {
    Matcher m = NUMERO.matcher(texto);
    if (!m.matches() || (m.group(1) != null && m.group(3) != null)) {
      return null;
    }
    String unidade = m.group(1) != null ? "R$" : m.group(3) != null ? "%" : "";
    return new Valor(new BigDecimal(m.group(2).replace(".", "").replace(',', '.')), unidade);
  }

  private static String normalizar(String texto) {
    return Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT)
        .replaceAll("\\s+", " ");
  }

  private static String formatar(BigDecimal numero) {
    NumberFormat formato = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR"));
    formato.setMaximumFractionDigits(2);
    return formato.format(numero.setScale(2, RoundingMode.HALF_UP));
  }
}
