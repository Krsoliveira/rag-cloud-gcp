package io.github.krsoliveira.rag.infrastructure.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.infrastructure.observability.CorrelationIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    this.mockMvc =
        MockMvcBuilders.standaloneSetup(new FalhaTesteController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new CorrelationIdFilter())
            .build();
  }

  @Test
  void deveRetornarProblemDetail404ComTodosCamposRfc9457EPropagarCorrelationId() throws Exception {
    mockMvc
        .perform(
            get("/teste/nao-encontrado")
                .header(CorrelationIdFilter.HEADER_CORRELATION_ID, "corr-abc-123"))
        .andExpect(status().isNotFound())
        .andExpect(header().string(CorrelationIdFilter.HEADER_CORRELATION_ID, "corr-abc-123"))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.title").value("Recurso não encontrado"))
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.detail").value("Documento inexistente."))
        .andExpect(jsonPath("$.instance").value("/teste/nao-encontrado"))
        .andExpect(jsonPath("$.correlationId").value("corr-abc-123"));
  }

  @Test
  void deveRetornarProblemDetail422ParaViolacaoDeDominio() throws Exception {
    mockMvc
        .perform(get("/teste/dominio"))
        .andExpect(status().isUnprocessableContent())
        .andExpect(header().exists(CorrelationIdFilter.HEADER_CORRELATION_ID))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.status").value(422))
        .andExpect(jsonPath("$.detail").value("Regra violada."))
        .andExpect(jsonPath("$.instance").value("/teste/dominio"))
        .andExpect(jsonPath("$.codigo").value("regra_invalida"));
  }

  @Test
  void deveRetornarProblemDetail400ParaBodyInvalido() throws Exception {
    mockMvc
        .perform(
            post("/teste/validacao")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.instance").value("/teste/validacao"))
        .andExpect(jsonPath("$.campos[0].campo").value("nome"));
  }

  @Test
  void rejeitaIdentificadorEParametrosInvalidosSemErroInterno() throws Exception {
    mockMvc
        .perform(get("/teste/id/invalido"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400));
    mockMvc
        .perform(get("/teste/id/550e8400-e29b-41d4-a716-446655440000").param("pagina", "abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400));
    mockMvc
        .perform(get("/teste/id/550e8400-e29b-41d4-a716-446655440000"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void rejeitaJsonMalformadoSemExporDetalhes() throws Exception {
    mockMvc
        .perform(post("/teste/validacao").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.detail").value("Os dados enviados na requisição são inválidos."));
  }

  @Test
  void deveRetornarProblemDetail500SemVazarDetalhesInternos() throws Exception {
    mockMvc
        .perform(get("/teste/inesperado"))
        .andExpect(status().isInternalServerError())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.type").value("about:blank"))
        .andExpect(jsonPath("$.status").value(500))
        .andExpect(jsonPath("$.detail").value("Erro interno ao processar a solicitação."))
        .andExpect(jsonPath("$.instance").value("/teste/inesperado"));
  }

  @RestController
  static class FalhaTesteController {

    @GetMapping("/teste/nao-encontrado")
    void naoEncontrado() {
      throw new RecursoNaoEncontradoException("doc_nao_encontrado", "Documento inexistente.");
    }

    @GetMapping("/teste/dominio")
    void dominio() {
      throw new ValidacaoDominioException("regra_invalida", "Regra violada.");
    }

    @PostMapping("/teste/validacao")
    void validacao(@Valid @RequestBody EntradaTeste entrada) {}

    @GetMapping("/teste/id/{id}")
    void id(@PathVariable UUID id, @RequestParam int pagina) {}

    @GetMapping("/teste/inesperado")
    void inesperado() {
      throw new RuntimeException("detalhe sensivel interno");
    }
  }

  record EntradaTeste(@NotBlank(message = "nome é obrigatório") String nome) {}
}
