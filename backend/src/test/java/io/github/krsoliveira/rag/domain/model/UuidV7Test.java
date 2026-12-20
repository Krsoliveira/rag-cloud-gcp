package io.github.krsoliveira.rag.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7Test {

  @Test
  void deveGerarUuidComVersao7EVarianteRfc9562() {
    UUID uuid = UuidV7.gerar();

    assertThat(uuid.version()).isEqualTo(7);
    assertThat(uuid.variant()).isEqualTo(2);
  }

  @Test
  void deveGerarTimestampMonotonicoEntreMilissegundosDistintos() throws InterruptedException {
    UUID primeiro = UuidV7.gerar();
    Thread.sleep(2);
    UUID segundo = UuidV7.gerar();

    long tsPrimeiro = primeiro.getMostSignificantBits() >>> 16;
    long tsSegundo = segundo.getMostSignificantBits() >>> 16;

    assertThat(tsSegundo).isGreaterThan(tsPrimeiro);
  }
}
