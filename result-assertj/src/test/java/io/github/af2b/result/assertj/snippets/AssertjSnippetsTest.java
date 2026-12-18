package io.github.af2b.result.assertj.snippets;

import static io.github.af2b.result.assertj.ResultAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.af2b.result.Result;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class AssertjSnippetsTest {

  private static Result<Integer, String> parse(String text) {
    return Result.attempt(NumberFormatException.class, () -> Integer.parseInt(text))
        .mapError(thrown -> "not a number: " + text);
  }

  @Test
  void assertsBothCases() {
    // @start region="assertions"
    assertThat(parse("42")).isOk().hasValue(42);
    assertThat(parse("x")).hasErrorSatisfying(error -> assertThat(error).startsWith("not"));
    assertThat(parse("x")).hasErrorInstanceOf(String.class);
    assertThat(parse("x")).extractingError().asString().endsWith("x");
    // @end
  }
}
