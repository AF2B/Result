package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ErrorContextTest {

  record NotFound(int id) {}

  @Test
  void recordsTheStepsInnermostFirst() {
    Result<String, ErrorContext<NotFound>> order =
        Result.<String, NotFound>err(new NotFound(42))
            .context("loading order 42")
            .mapError(error -> error.within("handling request"));
    var error = order.errorOptional().orElseThrow();
    assertEquals(new NotFound(42), error.error());
    assertEquals(
        new NonEmptyList<>("loading order 42", List.of("handling request")), error.trail());
    assertEquals("handling request: loading order 42: NotFound[id=42]", error.describe());
    assertEquals("x: 1", ErrorContext.of(1, "x").describe());
  }

  @Test
  void rootOfFindsTheErrorInsideEveryContext() {
    var inner = ErrorContext.of(new NotFound(42), "loading order 42");
    assertEquals(new NotFound(42), ErrorContext.rootOf(inner));
    assertEquals(new NotFound(42), ErrorContext.rootOf(ErrorContext.of(inner, "handling request")));
    assertEquals("plain", ErrorContext.rootOf("plain"));
    assertThrows(NullPointerException.class, () -> ErrorContext.rootOf(null));
  }

  @Test
  void describesAContextInAContextAsOneTrail() {
    var nested =
        Result.<String, NotFound>err(new NotFound(42))
            .context("loading order 42")
            .context("handling request")
            .errorOptional()
            .orElseThrow();
    assertEquals("handling request: loading order 42: NotFound[id=42]", nested.describe());
  }

  @Test
  void leavesASuccessAlone() {
    Supplier<String> never =
        () -> {
          throw new AssertionError("described a success");
        };
    assertEquals(Result.ok(1), Result.<Integer, String>ok(1).context("step"));
    assertEquals(Result.ok(1), Result.<Integer, String>ok(1).context(never));
  }

  @Test
  void describesLazily() {
    assertEquals(
        Result.err(ErrorContext.of("down", "saving")),
        Result.<Integer, String>err("down").context(() -> "saving"));
  }

  @Test
  void rejectsNull() {
    Result<Integer, String> failure = Result.err("down");
    assertThrows(NullPointerException.class, () -> failure.context((String) null));
    assertThrows(NullPointerException.class, () -> failure.context((Supplier<String>) null));
    assertThrows(NullPointerException.class, () -> failure.context(() -> null));
    assertThrows(NullPointerException.class, () -> ErrorContext.of(null, "x"));
    assertThrows(NullPointerException.class, () -> ErrorContext.of("e", null));
    assertThrows(NullPointerException.class, () -> new ErrorContext<>("e", null));
    assertThrows(NullPointerException.class, () -> ErrorContext.of("e", "x").within(null));
  }

  @Test
  void serializes() throws Exception {
    var error = ErrorContext.of("down", "saving").within("handling");
    assertEquals(error, Serialized.roundTrip(error));
  }
}
