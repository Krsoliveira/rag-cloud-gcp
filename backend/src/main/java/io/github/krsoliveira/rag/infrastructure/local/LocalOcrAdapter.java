package io.github.krsoliveira.rag.infrastructure.local;

import io.github.krsoliveira.rag.domain.port.OcrPort;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cloud.provider", havingValue = "local")
public class LocalOcrAdapter implements OcrPort {

  @Override
  public List<PaginaExtraida> extrairTextoPdf(byte[] conteudoPdf) {
    // Sem chamada externa no perfil local; PDFs escaneados exigem APP_CLOUD_PROVIDER=gcp.
    return List.of();
  }
}
