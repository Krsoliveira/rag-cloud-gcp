package io.github.krsoliveira.rag.infrastructure.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.krsoliveira.rag.infrastructure.observability.CorrelationIdFilter;
import io.github.krsoliveira.rag.infrastructure.persistence.AbstractPgVectorIntegrationTest;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@TestPropertySource(properties = "app.security.rate-limit-auth-per-minute=3")
class RateLimitECorsIntegrationTest extends AbstractPgVectorIntegrationTest {

  @Autowired private WebApplicationContext context;
  @Autowired private CorrelationIdFilter correlationIdFilter;

  @Autowired
  @Qualifier("springSecurityFilterChain")
  private Filter springSecurityFilterChain;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    this.mockMvc =
        MockMvcBuilders.webAppContextSetup(context)
            .addFilters(correlationIdFilter, springSecurityFilterChain)
            .build();
  }

  @Test
  void deveIgnorarXForwardedForForjadoEPreservarHeaderCorsNo429() throws Exception {
    String body = "{\"email\":\"alguem@exemplo.test\",\"senha\":\"SenhaErrada123\"}";
    String[] ipsForjados = {"1.1.1.1", "2.2.2.2", "3.3.3.3"};

    for (String ip : ipsForjados) {
      mockMvc
          .perform(
              post("/api/v1/auth/login")
                  .header("Origin", "http://localhost:5173")
                  .header("X-Forwarded-For", ip)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body))
          .andExpect(status().isUnauthorized())
          .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .header("Origin", "http://localhost:5173")
                .header("X-Forwarded-For", "4.4.4.4")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.status").value(429));
  }
}
