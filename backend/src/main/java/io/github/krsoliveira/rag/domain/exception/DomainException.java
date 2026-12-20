package io.github.krsoliveira.rag.domain.exception;

public class DomainException extends RuntimeException {

  private final String codigo;

  public DomainException(String codigo, String message) {
    super(message);
    this.codigo = codigo;
  }

  public String getCodigo() {
    return codigo;
  }
}
