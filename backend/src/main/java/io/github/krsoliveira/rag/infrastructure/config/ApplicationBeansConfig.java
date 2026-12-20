package io.github.krsoliveira.rag.infrastructure.config;

import io.github.krsoliveira.rag.application.service.AutenticacaoService;
import io.github.krsoliveira.rag.application.service.ConsultaHibridaService;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.PasswordHashPort;
import io.github.krsoliveira.rag.domain.port.RefreshTokenRepositoryPort;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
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
}
