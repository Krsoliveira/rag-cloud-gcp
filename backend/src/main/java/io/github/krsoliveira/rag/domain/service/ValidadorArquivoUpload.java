package io.github.krsoliveira.rag.domain.service;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.TipoArquivo;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public class ValidadorArquivoUpload {

  public static final long TAMANHO_MAXIMO_BYTES = 50L * 1024L * 1024L;
  private static final int TAMANHO_MAXIMO_NOME = 180;
  private static final byte[] MAGIC_PDF = {'%', 'P', 'D', 'F', '-'};
  private static final byte[] MAGIC_ZIP = {0x50, 0x4B, 0x03, 0x04};

  public record ArquivoValidado(
      String nomeSanitizado,
      TipoArquivo tipo,
      String contentTypeSeguro,
      String sha256,
      long tamanhoBytes) {}

  public ArquivoValidado validarESanitizar(
      String nomeOriginal, String contentTypeDeclarado, byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw new ValidacaoDominioException("arquivo_vazio", "O arquivo enviado está vazio.");
    }
    if (bytes.length > TAMANHO_MAXIMO_BYTES) {
      throw new ValidacaoDominioException(
          "arquivo_muito_grande", "O arquivo excede o limite máximo de 50 MB.");
    }

    String nomeSanitizado = sanitizarNome(nomeOriginal);
    TipoArquivo tipo = resolverTipoPorExtensao(nomeSanitizado);
    validarMagicBytes(tipo, bytes);

    String contentTypeSeguro = contentTypePorTipo(tipo);
    return new ArquivoValidado(
        nomeSanitizado, tipo, contentTypeSeguro, sha256Hex(bytes), bytes.length);
  }

  private String sanitizarNome(String nomeOriginal) {
    if (nomeOriginal == null || nomeOriginal.isBlank()) {
      throw new ValidacaoDominioException(
          "nome_arquivo_obrigatorio", "Nome do arquivo é obrigatório.");
    }
    String semDiretorio = nomeOriginal.replace('\\', '/');
    int ultimaBarra = semDiretorio.lastIndexOf('/');
    if (ultimaBarra >= 0) {
      semDiretorio = semDiretorio.substring(ultimaBarra + 1);
    }
    // Remove caracteres de controle e marcas Unicode bidirecionais (spoofing de extensão).
    String limpo =
        semDiretorio
            .replaceAll("[\\p{Cntrl}\\u202A-\\u202E\\u2066-\\u2069]", "")
            .replaceAll("[^\\p{L}\\p{N}._ -]", "_")
            .trim();
    if (limpo.isEmpty() || limpo.equals(".") || limpo.equals("..")) {
      throw new ValidacaoDominioException("nome_arquivo_invalido", "Nome do arquivo inválido.");
    }
    if (limpo.length() > TAMANHO_MAXIMO_NOME) {
      int ponto = limpo.lastIndexOf('.');
      String ext = ponto >= 0 ? limpo.substring(ponto) : "";
      limpo = limpo.substring(0, TAMANHO_MAXIMO_NOME - ext.length()) + ext;
    }
    return limpo;
  }

  private TipoArquivo resolverTipoPorExtensao(String nome) {
    int ponto = nome.lastIndexOf('.');
    if (ponto < 0 || ponto == nome.length() - 1) {
      throw new ValidacaoDominioException(
          "tipo_nao_suportado", "Extensão ausente. Use PDF, DOCX, TXT ou MD.");
    }
    String ext = nome.substring(ponto + 1).toLowerCase(Locale.ROOT);
    return switch (ext) {
      case "pdf" -> TipoArquivo.PDF;
      case "docx" -> TipoArquivo.DOCX;
      case "txt" -> TipoArquivo.TXT;
      case "md" -> TipoArquivo.MD;
      default ->
          throw new ValidacaoDominioException(
              "tipo_nao_suportado", "Tipo de arquivo não suportado. Use PDF, DOCX, TXT ou MD.");
    };
  }

  private void validarMagicBytes(TipoArquivo tipo, byte[] bytes) {
    switch (tipo) {
      case PDF -> {
        if (!comecaCom(bytes, MAGIC_PDF)) {
          throw new ValidacaoDominioException(
              "conteudo_invalido", "O conteúdo não corresponde a um arquivo PDF válido.");
        }
      }
      case DOCX -> {
        if (!comecaCom(bytes, MAGIC_ZIP)) {
          throw new ValidacaoDominioException(
              "conteudo_invalido", "O conteúdo não corresponde a um arquivo DOCX válido.");
        }
      }
      case TXT, MD -> {
        for (byte b : bytes) {
          if (b == 0) {
            throw new ValidacaoDominioException(
                "conteudo_invalido", "Arquivo de texto contém bytes binários inválidos.");
          }
        }
        try {
          StandardCharsets.UTF_8
              .newDecoder()
              .onMalformedInput(CodingErrorAction.REPORT)
              .onUnmappableCharacter(CodingErrorAction.REPORT)
              .decode(ByteBuffer.wrap(bytes));
        } catch (CharacterCodingException ex) {
          throw new ValidacaoDominioException(
              "encoding_invalido", "Arquivo de texto deve estar em UTF-8 válido.");
        }
      }
    }
  }

  private boolean comecaCom(byte[] bytes, byte[] prefixo) {
    if (bytes.length < prefixo.length) {
      return false;
    }
    for (int i = 0; i < prefixo.length; i++) {
      if (bytes[i] != prefixo[i]) {
        return false;
      }
    }
    return true;
  }

  private String contentTypePorTipo(TipoArquivo tipo) {
    return switch (tipo) {
      case PDF -> "application/pdf";
      case DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
      case TXT -> "text/plain";
      case MD -> "text/markdown";
    };
  }

  public static String sha256Hex(byte[] bytes) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", e);
    }
  }
}
