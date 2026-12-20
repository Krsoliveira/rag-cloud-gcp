package io.github.krsoliveira.rag.domain.exception;

public class CredenciaisInvalidasException extends DomainException {

  public CredenciaisInvalidasException(String codigo, String message) {
    super(codigo, message);
  }
}
