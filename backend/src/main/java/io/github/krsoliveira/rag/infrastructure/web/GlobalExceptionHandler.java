package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.domain.exception.ConflitoDominioException;
import io.github.krsoliveira.rag.domain.exception.CredenciaisInvalidasException;
import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.infrastructure.observability.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler implements ResponseBodyAdvice<Object> {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
  private static final URI DEFAULT_PROBLEM_TYPE = URI.create("about:blank");

  @ExceptionHandler(CredenciaisInvalidasException.class)
  public ProblemDetail handleCredenciaisInvalidas(
      CredenciaisInvalidasException ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
    problem.setTitle("Não autorizado");
    problem.setProperty("codigo", ex.getCodigo());
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(ConflitoDominioException.class)
  public ProblemDetail handleConflito(ConflitoDominioException ex, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    problem.setTitle("Conflito");
    problem.setProperty("codigo", ex.getCodigo());
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(RecursoNaoEncontradoException.class)
  public ProblemDetail handleNaoEncontrado(
      RecursoNaoEncontradoException ex, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    problem.setTitle("Recurso não encontrado");
    problem.setProperty("codigo", ex.getCodigo());
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(ValidacaoDominioException.class)
  public ProblemDetail handleValidacaoDominio(
      ValidacaoDominioException ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
    problem.setTitle("Regra de negócio violada");
    problem.setProperty("codigo", ex.getCodigo());
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleArgumentoInvalido(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    List<Map<String, String>> campos =
        ex.getBindingResult().getFieldErrors().stream()
            .map(err ->
                Map.of(
                    "campo",
                    err.getField(),
                    "mensagem",
                    err.getDefaultMessage() == null ? "Valor inválido" : err.getDefaultMessage()))
            .toList();

    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Um ou mais campos da requisição são inválidos.");
    problem.setTitle("Requisição inválida");
    problem.setProperty("campos", campos);
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ProblemDetail handleConstraintViolation(
      ConstraintViolationException ex, HttpServletRequest request) {
    List<Map<String, String>> campos =
        ex.getConstraintViolations().stream()
            .map(v ->
                Map.of(
                    "campo", v.getPropertyPath().toString(),
                    "mensagem", v.getMessage()))
            .toList();

    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Parâmetros da requisição inválidos.");
    problem.setTitle("Requisição inválida");
    problem.setProperty("campos", campos);
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler({
    TypeMismatchException.class,
    HttpMessageNotReadableException.class,
    ServletRequestBindingException.class,
    MissingServletRequestPartException.class,
    MultipartException.class,
    InvalidParameterException.class
  })
  public ProblemDetail handleRequisicaoInvalida(Exception ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Os dados enviados na requisição são inválidos.");
    problem.setTitle("Requisição inválida");
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler({
    NoResourceFoundException.class,
    HttpRequestMethodNotSupportedException.class,
    HttpMediaTypeNotSupportedException.class
  })
  public ProblemDetail handleErroHttp(Exception ex, HttpServletRequest request) {
    var status = ((ErrorResponse) ex).getStatusCode();
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(status, "A requisição não é suportada neste recurso.");
    problem.setTitle("Requisição não suportada");
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ProblemDetail handleUploadGrande(
      MaxUploadSizeExceededException ex, HttpServletRequest request) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.CONTENT_TOO_LARGE, "O arquivo enviado excede o limite máximo de 50 MB.");
    problem.setTitle("Arquivo muito grande");
    preencherMetadados(problem, request);
    return problem;
  }

  @ExceptionHandler(Exception.class)
  public ProblemDetail handleErroInesperado(Exception ex, HttpServletRequest request) {
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    log.error(
        "Erro inesperado ao processar requisição uri={} correlationId={}",
        request.getRequestURI(),
        correlationId,
        ex);

    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno ao processar a solicitação.");
    problem.setTitle("Erro interno do servidor");
    preencherMetadados(problem, request);
    return problem;
  }

  @Override
  public boolean supports(
      MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
    return true;
  }

  @Override
  public Object beforeBodyWrite(
      Object body,
      MethodParameter returnType,
      MediaType selectedContentType,
      Class<? extends HttpMessageConverter<?>> selectedConverterType,
      ServerHttpRequest request,
      ServerHttpResponse response) {
    if (body instanceof ProblemDetail problem) {
      if (problem.getType() == null) {
        problem.setType(DEFAULT_PROBLEM_TYPE);
      }
      if (problem.getInstance() == null) {
        problem.setInstance(URI.create(request.getURI().getPath()));
      }
    }
    return body;
  }

  private void preencherMetadados(ProblemDetail problem, HttpServletRequest request) {
    problem.setType(DEFAULT_PROBLEM_TYPE);
    problem.setInstance(URI.create(request.getRequestURI()));
    String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
    if (correlationId != null && !correlationId.isBlank()) {
      problem.setProperty("correlationId", correlationId);
    }
  }
}
