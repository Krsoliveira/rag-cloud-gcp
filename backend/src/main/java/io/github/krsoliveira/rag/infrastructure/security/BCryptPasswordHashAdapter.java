package io.github.krsoliveira.rag.infrastructure.security;

import io.github.krsoliveira.rag.domain.port.PasswordHashPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class BCryptPasswordHashAdapter implements PasswordHashPort {

  private static final int FORCA_BCRYPT = 12;
  private final PasswordEncoder encoder = new BCryptPasswordEncoder(FORCA_BCRYPT);

  @Override
  public String hash(String senhaPura) {
    return encoder.encode(senhaPura);
  }

  @Override
  public boolean confere(String senhaPura, String hash) {
    return encoder.matches(senhaPura, hash);
  }
}
