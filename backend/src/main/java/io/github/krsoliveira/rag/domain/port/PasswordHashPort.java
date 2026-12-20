package io.github.krsoliveira.rag.domain.port;

public interface PasswordHashPort {

  String hash(String senhaPura);

  boolean confere(String senhaPura, String hash);
}
