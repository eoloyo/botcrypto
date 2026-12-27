package be.simpl.vocabulary;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class VocabularyManagerApplication {
  public static void main(String[] args) {
    org.slf4j.MDC.put("traceId", "none");
    org.slf4j.MDC.put("correlationId", "none");
    org.slf4j.MDC.put("operationId", "startup");
    SpringApplication.run(VocabularyManagerApplication.class, args);
  }
}
