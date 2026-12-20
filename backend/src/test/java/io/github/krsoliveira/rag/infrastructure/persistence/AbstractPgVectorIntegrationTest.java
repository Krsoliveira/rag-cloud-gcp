package io.github.krsoliveira.rag.infrastructure.persistence;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Contêiner PostgreSQL 17 + pgvector compartilhado por toda a suíte de integração. */
public abstract class AbstractPgVectorIntegrationTest {

  protected static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
          DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

  static {
    POSTGRES.start();
  }

  @DynamicPropertySource
  static void configurarDatasource(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("app.cloud.provider", () -> "local");
    registry.add(
        "app.security.jwt-secret", () -> "chave-de-teste-jwt-com-pelo-menos-32-caracteres-2026");
    registry.add("app.security.cors-allowed-origins", () -> "http://localhost:5173");
    registry.add("logging.structured.format.console", () -> "");
  }
}
