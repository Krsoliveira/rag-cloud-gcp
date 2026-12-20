package io.github.krsoliveira.rag.domain.exception;

public class IngestaoIrrecuperavelException extends DomainException {

  public IngestaoIrrecuperavelException(String codigo, String message) {
    super(codigo, message);
  }
}
