package io.github.krsoliveira.rag.infrastructure.local;

import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.port.DocumentoStoragePort;
import io.github.krsoliveira.rag.infrastructure.config.IngestProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "local")
public class LocalDocumentoStorageAdapter implements DocumentoStoragePort {

  private static final String PREFIXO_URI = "local://";
  private final Path raiz;

  public LocalDocumentoStorageAdapter(IngestProperties ingestProperties) {
    this.raiz = Path.of(ingestProperties.localStorageDir()).toAbsolutePath().normalize();
  }

  @Override
  public String salvar(
      UUID usuarioId,
      UUID documentoId,
      String nomeSanitizado,
      byte[] conteudo,
      String contentType) {
    String relativo = "usuarios/" + usuarioId + "/documentos/" + documentoId + "/" + nomeSanitizado;
    Path destino = resolverSeguro(relativo);
    try {
      Files.createDirectories(destino.getParent());
      Files.write(destino, conteudo);
      return PREFIXO_URI + relativo;
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao gravar arquivo no storage local.", ex);
    }
  }

  @Override
  public byte[] baixar(UUID usuarioId, String storageUri) {
    String relativo = extrairEValidarEscopoUsuario(usuarioId, storageUri);
    Path origem = resolverSeguro(relativo);
    try {
      return Files.readAllBytes(origem);
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao ler arquivo no storage local.", ex);
    }
  }

  @Override
  public void removerSeExistir(UUID usuarioId, String storageUri) {
    String relativo = extrairEValidarEscopoUsuario(usuarioId, storageUri);
    Path alvo = resolverSeguro(relativo);
    try {
      Files.deleteIfExists(alvo);
    } catch (IOException ex) {
      throw new IllegalStateException("Falha ao remover arquivo no storage local.", ex);
    }
  }

  private String extrairEValidarEscopoUsuario(UUID usuarioId, String storageUri) {
    if (storageUri == null || !storageUri.startsWith(PREFIXO_URI)) {
      throw new ValidacaoDominioException("storage_uri_invalida", "URI de storage inválida.");
    }
    String relativo = storageUri.substring(PREFIXO_URI.length());
    String prefixoEsperado = "usuarios/" + usuarioId + "/";
    if (!relativo.startsWith(prefixoEsperado)) {
      throw new ValidacaoDominioException(
          "storage_acesso_negado", "URI fora do escopo do usuário.");
    }
    return relativo;
  }

  private Path resolverSeguro(String relativo) {
    Path resolvido = raiz.resolve(relativo).normalize();
    if (!resolvido.startsWith(raiz)) {
      throw new ValidacaoDominioException(
          "path_traversal_detectado", "Caminho de armazenamento inválido.");
    }
    return resolvido;
  }
}
