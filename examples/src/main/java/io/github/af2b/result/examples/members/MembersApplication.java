package io.github.af2b.result.examples.members;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts the API on port 8080. */
@SpringBootApplication
public class MembersApplication {

  /**
   * Runs the example.
   *
   * @param arguments the arguments of Spring Boot, such as {@code --server.port=9090}
   */
  public static void main(String[] arguments) {
    SpringApplication.run(MembersApplication.class, arguments);
  }
}
