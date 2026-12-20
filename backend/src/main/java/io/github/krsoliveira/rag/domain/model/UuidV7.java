package io.github.krsoliveira.rag.domain.model;

import java.security.SecureRandom;
import java.util.UUID;

/** Gerador de UUID v7 conforme RFC 9562 (48 bits de timestamp Unix em milissegundos). */
public final class UuidV7 {

  private static final SecureRandom RANDOM = new SecureRandom();
  private static final long TIMESTAMP_MASK = 0xFFFFFFFFFFFFL;
  private static final long VERSION_7_BITS = 0x7000L;
  private static final long RAND_A_MASK = 0x0FFFL;
  private static final long VARIANT_RFC_BITS = 0x8000000000000000L;
  private static final long RAND_B_MASK = 0x3FFFFFFFFFFFFFFFL;

  private UuidV7() {}

  public static UUID gerar() {
    long timestampMs = System.currentTimeMillis() & TIMESTAMP_MASK;
    long randA = RANDOM.nextLong() & RAND_A_MASK;
    long randB = RANDOM.nextLong() & RAND_B_MASK;

    long msb = (timestampMs << 16) | VERSION_7_BITS | randA;
    long lsb = VARIANT_RFC_BITS | randB;
    return new UUID(msb, lsb);
  }
}
