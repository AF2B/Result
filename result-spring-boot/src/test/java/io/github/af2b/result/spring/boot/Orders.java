package io.github.af2b.result.spring.boot;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// The same controller runs on Spring MVC and on Spring WebFlux.
@RestController
class Orders {

  static final int KNOWN = 1;
  static final int CLOSED = 2;
  static final String ORDER_JSON = "{\"id\":1,\"item\":\"book\"}";
  static final String FOUND_LOOKUP_JSON = "{\"id\":1,\"order\":{\"ok\":" + ORDER_JSON + "}}";
  static final String CLOSED_LOOKUP_JSON = "{\"id\":2,\"order\":{\"err\":{}}}";

  record Order(int id, String item) {}

  // A body that holds a result, which the JSON mapper of the application writes.
  record Lookup(int id, Result<Order, OrderError> order) {}

  sealed interface OrderError {
    @ResponseStatus(code = HttpStatus.NOT_FOUND, reason = "No such order.")
    record NotFound(int id) implements OrderError {}

    @ResponseStatus(HttpStatus.CONFLICT)
    record Closed() implements OrderError {}
  }

  static Result<Order, OrderError> find(int id) {
    return switch (id) {
      case KNOWN -> Result.ok(new Order(id, "book"));
      case CLOSED -> Result.err(new OrderError.Closed());
      default -> Result.err(new OrderError.NotFound(id));
    };
  }

  @GetMapping("/orders/{id}")
  Result<Order, OrderError> order(@PathVariable("id") int id) {
    return find(id);
  }

  @GetMapping("/lookups/{id}")
  Lookup lookup(@PathVariable("id") int id) {
    return new Lookup(id, find(id));
  }

  @DeleteMapping("/orders/{id}")
  Result<Unit, OrderError> cancel(@PathVariable("id") int id) {
    return find(id).map(order -> Unit.INSTANCE);
  }
}
