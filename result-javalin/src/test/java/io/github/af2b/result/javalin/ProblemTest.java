package io.github.af2b.result.javalin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.javalin.http.HttpStatus;
import java.net.URI;
import org.junit.jupiter.api.Test;

class ProblemTest {

  @Test
  void ofTitlesTheProblemWithTheReasonPhrase() {
    assertEquals(
        new Problem(Problem.BLANK, "I'm a Teapot", 418, "short"),
        Problem.of(HttpStatus.IM_A_TEAPOT, "short"));
    assertEquals(new Problem(Problem.BLANK, "Gone", 410, null), Problem.of(410, null));
  }

  @Test
  void ofTitlesAnUnknownStatusWithItsCode() {
    assertEquals(new Problem(Problem.BLANK, "HTTP 299", 299, "odd"), Problem.of(299, "odd"));
  }

  @Test
  void acceptsEveryHttpStatus() {
    assertEquals(100, new Problem(Problem.BLANK, "Continue", 100, null).status());
    assertEquals(599, new Problem(Problem.BLANK, "HTTP 599", 599, null).status());
  }

  @Test
  void rejectsWhatIsNotAnHttpStatus() {
    var below = assertThrows(IllegalArgumentException.class, () -> Problem.of(99, null));
    assertEquals("Not an HTTP status: 99", below.getMessage());
    assertThrows(IllegalArgumentException.class, () -> Problem.of(600, null));
  }

  @Test
  void rejectsMissingMembers() {
    var type = URI.create("https://members.test/enrolled");
    assertThrows(NullPointerException.class, () -> new Problem(null, "Enrolled", 409, null));
    assertThrows(NullPointerException.class, () -> new Problem(type, null, 409, null));
    assertThrows(NullPointerException.class, () -> Problem.of((HttpStatus) null, null));
  }
}
