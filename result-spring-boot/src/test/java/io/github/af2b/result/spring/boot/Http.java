package io.github.af2b.result.spring.boot;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

// Calls a running application over HTTP and reads the answer whatever its status.
final class Http {

  record Answer(int status, String contentType, String body) {}

  private Http() {}

  static Answer send(int port, HttpMethod method, String path) {
    return RestClient.create("http://localhost:" + port)
        .method(method)
        .uri(path)
        .accept(MediaType.APPLICATION_JSON)
        .exchange((request, response) -> {
          try (var body = response.getBody()) {
            return new Answer(
                response.getStatusCode().value(),
                String.valueOf(response.getHeaders().getContentType()),
                new String(body.readAllBytes(), StandardCharsets.UTF_8));
          }
        });
  }
}
