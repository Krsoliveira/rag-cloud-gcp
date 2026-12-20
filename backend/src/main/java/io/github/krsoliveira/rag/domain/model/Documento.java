package io.github.krsoliveira.rag.domain.model;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import java.time.Instant;
import java.util.UUID;

public record Documento(
    UUID id,
    UUID usuarioId,
    String nomeOriginal,
    String categoria,
    TipoArquivo tipoArquivo,
    long tamanhoBytes,
    String sha256,
    String storageUri,
    StatusDocumento status,
    String mensagemErro,
    int versao,
    Instant criadoEm,
    Instant atualizadoEm) {

  public Documento {
    if (id == null) {
      throw new ValidacaoDominioException(
          "documento_id_obrigatorio", "ID do documento é obrigatório.");
    }
    if (usuarioId == null) {
      throw new ValidacaoDominioException("usuario_id_obrigatorio", "ID do usuário é obrigatório.");
    }
    if (nomeOriginal == null || nomeOriginal.isBlank()) {
      throw new ValidacaoDominioException(
          "nome_documento_obrigatorio", "Nome original do documento é obrigatório.");
    }
    if (categoria == null || categoria.isBlank()) {
      throw new ValidacaoDominioException(
          "categoria_obrigatoria", "Categoria do documento é obrigatória.");
    }
    if (tipoArquivo == null) {
      throw new ValidacaoDominioException(
          "tipo_arquivo_obrigatorio", "Tipo de arquivo é obrigatório.");
    }
    if (tamanhoBytes <= 0) {
      throw new ValidacaoDominioException(
          "tamanho_invalido", "Tamanho do arquivo deve ser maior que zero.");
    }
    if (sha256 == null || sha256.length() != 64) {
      throw new ValidacaoDominioException(
          "sha256_invalido", "Hash SHA-256 deve possuir 64 caracteres hexadecimais.");
    }
    if (storageUri == null || storageUri.isBlank()) {
      throw new ValidacaoDominioException(
          "storage_uri_obrigatoria", "URI de armazenamento é obrigatória.");
    }
    if (status == null) {
      throw new ValidacaoDominioException(
          "status_obrigatorio", "Status do documento é obrigatório.");
    }
    if (versao < 1) {
      throw new ValidacaoDominioException(
          "versao_invalida", "Versão do documento deve ser maior ou igual a 1.");
    }
  }
}
