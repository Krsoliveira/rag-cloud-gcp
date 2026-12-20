package io.github.krsoliveira.rag.domain.exception;

public class RecursoNaoEncontradoException extends DomainException {

  public RecursoNaoEncontradoException(String codigo, String message) {
    super(codigo, message);
  }
}
