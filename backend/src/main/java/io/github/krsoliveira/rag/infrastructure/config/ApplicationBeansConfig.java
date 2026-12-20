package io.github.krsoliveira.rag.infrastructure.config;

import io.github.krsoliveira.rag.application.service.AutenticacaoService;
import io.github.krsoliveira.rag.application.service.ChatRagService;
import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.application.service.IngestaoDocumentoService;
import io.github.krsoliveira.rag.domain.port.ConversaRepositoryPort;
import io.github.krsoliveira.rag.domain.port.DocumentoRepositoryPort;
import io.github.krsoliveira.rag.domain.port.DocumentoStoragePort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.ExtratorTextoPort;
import io.github.krsoliveira.rag.domain.port.FilaIngestaoPort;
import io.github.krsoliveira.rag.domain.port.GeradorRespostaPort;
import io.github.krsoliveira.rag.domain.port.OcrPort;
import io.github.krsoliveira.rag.domain.port.PasswordHashPort;
import io.github.krsoliveira.rag.domain.port.RefreshTokenRepositoryPort;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import io.github.krsoliveira.rag.domain.service.ChunkerEstruturado;
import io.github.krsoliveira.rag.domain.service.ValidadorArquivoUpload;
import io.github.krsoliveira.rag.infrastructure.security.SecurityProperties;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicationBeansConfig {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  ValidadorArquivoUpload validadorArquivoUpload() {
    return new ValidadorArquivoUpload();
  }

  @Bean
  ChunkerEstruturado chunkerEstruturado(RagProperties ragProperties) {
    return new ChunkerEstruturado(
        ragProperties.chunkMaxTokens(), ragProperties.chunkOverlapTokens());
  }

  @Bean
  ConsultaHibridaService consultaHibridaService(
      EmbeddingPort embeddingPort, VectorStorePort vectorStorePort, RagProperties ragProperties) {
    return new ConsultaHibridaService(
        embeddingPort,
        vectorStorePort,
        ragProperties.retrievalTopKDefault(),
        ragProperties.retrievalTopKMax(),
        ragProperties.hybridRrfK());
  }

  @Bean
  AutenticacaoService autenticacaoService(
      UsuarioRepositoryPort usuarioRepository,
      RefreshTokenRepositoryPort refreshTokenRepository,
      PasswordHashPort passwordHashPort,
      TokenJwtPort tokenJwtPort,
      SecurityProperties securityProperties,
      Clock clock) {
    return new AutenticacaoService(
        usuarioRepository,
        refreshTokenRepository,
        passwordHashPort,
        tokenJwtPort,
        securityProperties.jwtRefreshTtlSeconds(),
        clock);
  }

  @Bean
  IngestaoDocumentoService ingestaoDocumentoService(
      ValidadorArquivoUpload validadorArquivo,
      ChunkerEstruturado chunker,
      DocumentoStoragePort storagePort,
      DocumentoRepositoryPort documentoRepository,
      FilaIngestaoPort filaIngestaoPort,
      ExtratorTextoPort extratorTextoPort,
      OcrPort ocrPort,
      EmbeddingPort embeddingPort,
      VectorStorePort vectorStorePort,
      Clock clock) {
    return new IngestaoDocumentoService(
        validadorArquivo,
        chunker,
        storagePort,
        documentoRepository,
        filaIngestaoPort,
        extratorTextoPort,
        ocrPort,
        embeddingPort,
        vectorStorePort,
        clock);
  }

  @Bean
  ChatRagService chatRagService(
      ConversaRepositoryPort conversaRepository,
      ConsultaHibridaService consultaHibridaService,
      GeradorRespostaPort geradorRespostaPort,
      RagProperties ragProperties,
      Clock clock) {
    return new ChatRagService(
        conversaRepository,
        consultaHibridaService,
        geradorRespostaPort,
        ragProperties.policyGateMinVectorScore(),
        clock);
  }
}
