package io.github.krsoliveira.rag.infrastructure.gcp;

import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.port.DocumentoStoragePort;
import io.github.krsoliveira.rag.infrastructure.config.GcpProperties;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "gcp")
public class GcsDocumentoStorageAdapter implements DocumentoStoragePort {

  private final GcpProperties properties;
  private final GcpCredentialsProvider credentialsProvider;

  public GcsDocumentoStorageAdapter(
      GcpProperties properties, GcpCredentialsProvider credentialsProvider) {
    this.properties = properties;
    this.credentialsProvider = credentialsProvider;
  }

  @Override
  public String salvar(
      UUID usuarioId,
      UUID documentoId,
      String nomeSanitizado,
      byte[] conteudo,
      String contentType) {
    String bucket = exigirBucket();
    String objectName =
        "usuarios/" + usuarioId + "/documentos/" + documentoId + "/" + nomeSanitizado;
    BlobId blobId = BlobId.of(bucket, objectName);
    BlobInfo info =
        BlobInfo.newBuilder(blobId)
            .setContentType(contentType)
            .setMetadata(Map.of("documento_id", documentoId.toString()))
            .build();
    criarCliente().create(info, conteudo);
    return "gs://" + bucket + "/" + objectName;
  }

  @Override
  public byte[] baixar(UUID usuarioId, String storageUri) {
    BlobId blobId = parseEValidarEscopo(usuarioId, storageUri);
    return criarCliente().readAllBytes(blobId);
  }

  @Override
  public void removerSeExistir(UUID usuarioId, String storageUri) {
    BlobId blobId = parseEValidarEscopo(usuarioId, storageUri);
    criarCliente().delete(blobId);
  }

  private BlobId parseEValidarEscopo(UUID usuarioId, String storageUri) {
    String bucket = exigirBucket();
    String prefixoEsperado = "gs://" + bucket + "/usuarios/" + usuarioId + "/";
    if (storageUri == null || !storageUri.startsWith(prefixoEsperado)) {
      throw new ValidacaoDominioException(
          "storage_acesso_negado", "URI GCS fora do escopo do usuário.");
    }
    String objectName = storageUri.substring(("gs://" + bucket + "/").length());
    return BlobId.of(bucket, objectName);
  }

  private String exigirBucket() {
    if (properties.storageBucket() == null || properties.storageBucket().isBlank()) {
      throw new IllegalStateException("GCP_STORAGE_BUCKET é obrigatório quando provider=gcp.");
    }
    return properties.storageBucket().trim();
  }

  private Storage criarCliente() {
    return StorageOptions.newBuilder()
        .setProjectId(credentialsProvider.exigirProjectId())
        .setCredentials(credentialsProvider.carregarCredenciais())
        .build()
        .getService();
  }
}
