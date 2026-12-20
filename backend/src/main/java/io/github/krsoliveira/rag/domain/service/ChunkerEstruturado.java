package io.github.krsoliveira.rag.domain.service;

import io.github.krsoliveira.rag.domain.model.BlocoExtraido;
import io.github.krsoliveira.rag.domain.model.ChunkTexto;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Segmentador estruturado que respeita headings, tabelas Markdown, blocos de código e parágrafos,
 * aplicando sobreposição determinística dentro da mesma seção.
 */
public class ChunkerEstruturado {

  private static final Pattern HEADING_MD = Pattern.compile("^(#{1,6})\\s+(.+)$");
  private static final int TOKENS_MIN_CAUDA = 12;

  private final int maxTokens;
  private final int overlapTokens;

  public ChunkerEstruturado(int maxTokens, int overlapTokens) {
    if (maxTokens < 10) {
      throw new IllegalArgumentException("maxTokens deve ser >= 10.");
    }
    if (overlapTokens < 0 || overlapTokens >= maxTokens) {
      throw new IllegalArgumentException("overlapTokens deve estar entre 0 e maxTokens - 1.");
    }
    this.maxTokens = maxTokens;
    this.overlapTokens = overlapTokens;
  }

  public List<ChunkTexto> segmentar(List<BlocoExtraido> blocos) {
    if (blocos == null || blocos.isEmpty()) {
      return List.of();
    }

    List<Segmento> segmentos = new ArrayList<>();
    for (BlocoExtraido bloco : blocos) {
      if (bloco == null || bloco.texto() == null) {
        continue;
      }
      String texto = normalizar(bloco.texto());
      if (texto.isEmpty()) {
        continue;
      }
      extrairSegmentosEstruturados(
          texto, bloco.paginaInicio(), bloco.paginaFim(), bloco.secao(), segmentos);
    }

    if (segmentos.isEmpty()) {
      return List.of();
    }

    List<ChunkDraft> rascunhos = agruparEmChunks(segmentos);
    List<ChunkTexto> resultado = new ArrayList<>(rascunhos.size());
    for (int i = 0; i < rascunhos.size(); i++) {
      ChunkDraft draft = rascunhos.get(i);
      String conteudo = draft.conteudo.trim();
      if (conteudo.isEmpty() || !contemCaractereUtil(conteudo)) {
        continue;
      }
      String hash = ValidadorArquivoUpload.sha256Hex(conteudo.getBytes(StandardCharsets.UTF_8));
      resultado.add(
          new ChunkTexto(
              resultado.size(),
              draft.paginaInicio,
              draft.paginaFim,
              draft.secao,
              conteudo,
              hash,
              contarTokens(conteudo)));
    }
    return resultado;
  }

  private void extrairSegmentosEstruturados(
      String texto,
      Integer pagInicio,
      Integer pagFim,
      String secaoInicial,
      List<Segmento> destino) {
    String[] linhas = texto.split("\n", -1);
    String secaoAtual = (secaoInicial == null || secaoInicial.isBlank()) ? null : secaoInicial;
    StringBuilder paragrafo = new StringBuilder();
    int i = 0;

    while (i < linhas.length) {
      String linha = linhas[i];
      String trimmed = linha.trim();

      if (trimmed.startsWith("```")) {
        despejarParagrafo(paragrafo, pagInicio, pagFim, secaoAtual, destino);
        StringBuilder codigo = new StringBuilder(linha);
        i++;
        while (i < linhas.length) {
          codigo.append('\n').append(linhas[i]);
          if (linhas[i].trim().startsWith("```")) {
            i++;
            break;
          }
          i++;
        }
        adicionarSegmentoComLimite(codigo.toString(), pagInicio, pagFim, secaoAtual, destino);
        continue;
      }

      Matcher headingMatcher = HEADING_MD.matcher(trimmed);
      if (headingMatcher.matches()) {
        despejarParagrafo(paragrafo, pagInicio, pagFim, secaoAtual, destino);
        secaoAtual = headingMatcher.group(2).trim();
        i++;
        continue;
      }

      if (pareceLinhaTabela(trimmed)) {
        despejarParagrafo(paragrafo, pagInicio, pagFim, secaoAtual, destino);
        List<String> linhasTabela = new ArrayList<>();
        while (i < linhas.length && pareceLinhaTabela(linhas[i].trim())) {
          linhasTabela.add(linhas[i]);
          i++;
        }
        dividirTabela(linhasTabela, pagInicio, pagFim, secaoAtual, destino);
        continue;
      }

      if (trimmed.isEmpty()) {
        despejarParagrafo(paragrafo, pagInicio, pagFim, secaoAtual, destino);
      } else {
        if (!paragrafo.isEmpty()) {
          paragrafo.append('\n');
        }
        paragrafo.append(linha);
      }
      i++;
    }
    despejarParagrafo(paragrafo, pagInicio, pagFim, secaoAtual, destino);
  }

  private void dividirTabela(
      List<String> linhasTabela,
      Integer pagInicio,
      Integer pagFim,
      String secao,
      List<Segmento> destino) {
    String tabelaCompleta = String.join("\n", linhasTabela);
    if (contarTokens(tabelaCompleta) <= maxTokens || linhasTabela.size() <= 2) {
      destino.add(new Segmento(pagInicio, pagFim, secao, tabelaCompleta, true));
      return;
    }
    // Repete cabeçalho + linha separadora em cada fatia para preservar semântica tabular.
    String cabecalho = linhasTabela.get(0) + "\n" + linhasTabela.get(1);
    int tokensCabecalho = contarTokens(cabecalho);
    StringBuilder bloco = new StringBuilder(cabecalho);
    int tokensBloco = tokensCabecalho;
    for (int i = 2; i < linhasTabela.size(); i++) {
      String row = linhasTabela.get(i);
      int tokensRow = contarTokens(row);
      if (tokensBloco + tokensRow > maxTokens && tokensBloco > tokensCabecalho) {
        destino.add(new Segmento(pagInicio, pagFim, secao, bloco.toString(), true));
        bloco = new StringBuilder(cabecalho);
        tokensBloco = tokensCabecalho;
      }
      bloco.append('\n').append(row);
      tokensBloco += tokensRow;
    }
    if (tokensBloco > tokensCabecalho) {
      destino.add(new Segmento(pagInicio, pagFim, secao, bloco.toString(), true));
    }
  }

  private void despejarParagrafo(
      StringBuilder paragrafo,
      Integer pagInicio,
      Integer pagFim,
      String secao,
      List<Segmento> destino) {
    String conteudo = paragrafo.toString().trim();
    paragrafo.setLength(0);
    if (!conteudo.isEmpty()) {
      adicionarSegmentoComLimite(conteudo, pagInicio, pagFim, secao, destino);
    }
  }

  private void adicionarSegmentoComLimite(
      String texto, Integer pagInicio, Integer pagFim, String secao, List<Segmento> destino) {
    if (contarTokens(texto) <= maxTokens) {
      destino.add(new Segmento(pagInicio, pagFim, secao, texto, false));
      return;
    }
    String[] sentencas = texto.split("(?<=[.!?])\\s+");
    StringBuilder atual = new StringBuilder();
    for (String s : sentencas) {
      if (contarTokens(s) > maxTokens) {
        if (!atual.isEmpty()) {
          destino.add(new Segmento(pagInicio, pagFim, secao, atual.toString(), false));
          atual.setLength(0);
        }
        dividirPorPalavras(s, pagInicio, pagFim, secao, destino);
        continue;
      }
      if (!atual.isEmpty() && contarTokens(atual + " " + s) > maxTokens) {
        destino.add(new Segmento(pagInicio, pagFim, secao, atual.toString(), false));
        atual.setLength(0);
      }
      if (!atual.isEmpty()) {
        atual.append(' ');
      }
      atual.append(s);
    }
    if (!atual.isEmpty()) {
      destino.add(new Segmento(pagInicio, pagFim, secao, atual.toString(), false));
    }
  }

  private void dividirPorPalavras(
      String texto, Integer pagInicio, Integer pagFim, String secao, List<Segmento> destino) {
    String[] palavras = texto.split("\\s+");
    int idx = 0;
    while (idx < palavras.length) {
      int fim = Math.min(idx + maxTokens, palavras.length);
      String fatia = String.join(" ", Arrays.copyOfRange(palavras, idx, fim));
      destino.add(new Segmento(pagInicio, pagFim, secao, fatia, false));
      if (fim == palavras.length) {
        break;
      }
      idx = Math.max(idx + 1, fim - overlapTokens);
    }
  }

  private List<ChunkDraft> agruparEmChunks(List<Segmento> segmentos) {
    List<ChunkDraft> chunks = new ArrayList<>();
    StringBuilder atual = new StringBuilder();
    int tokensAtual = 0;
    Integer pagInicio = null;
    Integer pagFim = null;
    String secaoAtual = null;

    for (Segmento seg : segmentos) {
      int tokensSeg = contarTokens(seg.texto);
      boolean mudouSecao = secaoAtual != null && !secaoAtual.equals(seg.secao);

      if (!atual.isEmpty() && (mudouSecao || tokensAtual + tokensSeg > maxTokens)) {
        String textoFechado = atual.toString();
        chunks.add(new ChunkDraft(pagInicio, pagFim, secaoAtual, textoFechado));

        atual.setLength(0);
        tokensAtual = 0;
        if (!mudouSecao && !seg.atomico && overlapTokens > 0) {
          String cauda = extrairUltimosTokens(textoFechado, overlapTokens);
          if (!cauda.isEmpty() && contarTokens(cauda) + tokensSeg <= maxTokens) {
            atual.append(cauda);
            tokensAtual = contarTokens(cauda);
          }
        }
        pagInicio = seg.paginaInicio;
        pagFim = seg.paginaFim;
        secaoAtual = seg.secao;
      }

      if (atual.isEmpty()) {
        pagInicio = seg.paginaInicio;
        pagFim = seg.paginaFim;
        secaoAtual = seg.secao;
      } else {
        atual.append("\n\n");
        pagFim = combinarPaginaFim(pagFim, seg.paginaFim);
      }
      atual.append(seg.texto);
      tokensAtual += tokensSeg;
    }

    if (!atual.isEmpty()) {
      String ultimo = atual.toString();
      if (!chunks.isEmpty()
          && contarTokens(ultimo) < TOKENS_MIN_CAUDA
          && mesmoContextoSecao(chunks.getLast().secao, secaoAtual)
          && contarTokens(chunks.getLast().conteudo) + contarTokens(ultimo) <= maxTokens) {
        ChunkDraft anterior = chunks.removeLast();
        chunks.add(
            new ChunkDraft(
                anterior.paginaInicio,
                combinarPaginaFim(anterior.paginaFim, pagFim),
                anterior.secao,
                anterior.conteudo + "\n\n" + ultimo));
      } else {
        chunks.add(new ChunkDraft(pagInicio, pagFim, secaoAtual, ultimo));
      }
    }
    return chunks;
  }

  private String extrairUltimosTokens(String texto, int quantidade) {
    String[] tokens = texto.trim().split("\\s+");
    if (tokens.length <= quantidade) {
      return "";
    }
    return String.join(" ", Arrays.copyOfRange(tokens, tokens.length - quantidade, tokens.length));
  }

  private boolean pareceLinhaTabela(String trimmed) {
    return trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length() > 2;
  }

  private boolean mesmoContextoSecao(String s1, String s2) {
    return (s1 == null && s2 == null) || (s1 != null && s1.equals(s2));
  }

  private Integer combinarPaginaFim(Integer atual, Integer novo) {
    if (atual == null) {
      return novo;
    }
    if (novo == null) {
      return atual;
    }
    return Math.max(atual, novo);
  }

  private String normalizar(String texto) {
    return texto
        .replace("\u0000", "")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replaceAll("\n{3,}", "\n\n")
        .trim();
  }

  private boolean contemCaractereUtil(String texto) {
    return texto.codePoints().anyMatch(Character::isLetterOrDigit);
  }

  public static int contarTokens(String texto) {
    if (texto == null || texto.isBlank()) {
      return 0;
    }
    return texto.trim().split("\\s+").length;
  }

  private record Segmento(
      Integer paginaInicio, Integer paginaFim, String secao, String texto, boolean atomico) {}

  private record ChunkDraft(
      Integer paginaInicio, Integer paginaFim, String secao, String conteudo) {}
}
