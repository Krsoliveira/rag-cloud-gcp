package io.github.krsoliveira.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RagCloudApplication {

  public static void main(String[] args) {
    SpringApplication.run(RagCloudApplication.class, args);
  }
}
