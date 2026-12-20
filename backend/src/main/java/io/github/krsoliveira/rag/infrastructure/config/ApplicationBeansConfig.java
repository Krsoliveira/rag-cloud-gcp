package io.github.krsoliveira.rag.infrastructure.config;

import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicationBeansConfig {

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
}
