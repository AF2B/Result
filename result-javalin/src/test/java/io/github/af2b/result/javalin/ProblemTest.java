package io.github.af2b.result.javalin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.javalin.http.HttpStatus;
import java.net.URI;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    assertEquals(new Problem(Problem.BLANK, "HTTP 599", 599, "odd"), Problem.of(599, "odd"));
  }

  @Test
  void acceptsEveryErrorStatus() {
    assertEquals(400, new Problem(Problem.BLANK, "Bad Request", 400, null).status());
    assertEquals(599, new Problem(Problem.BLANK, "HTTP 599", 599, null).status());
  }

  @Test
  void rejectsWhatIsNotTheStatusOfAnError() {
    var below = assertThrows(IllegalArgumentException.class, () -> Problem.of(399, null));
    assertEquals("Not the HTTP status of an error: 399", below.getMessage());
    for (var status : List.of(99, 100, 200, 204, 302, 600)) {
      assertThrows(IllegalArgumentException.class, () -> Problem.of(status, null), "" + status);
    }
  }

  private static final URI ENROLLED = URI.create("https://members.test/enrolled");
  private static final URI OCCURRENCE = URI.create("/members/M-001");

  @Test
  void aProblemHasNoInstanceOrExtensionByDefault() {
    var problem = Problem.of(HttpStatus.CONFLICT, "M-001 is enrolled");
    assertNull(problem.instance());
    assertEquals(Map.of(), problem.properties());
  }

  @Test
  void withersChangeOneMemberAndKeepTheOthers() {
    var problem =
        Problem.of(HttpStatus.CONFLICT, "M-001 is enrolled")
            .withProperty("member", "M-001")
            .withType(ENROLLED)
            .withInstance(OCCURRENCE);
    assertEquals(
        new Problem(
            ENROLLED, "Conflict", 409, "M-001 is enrolled", OCCURRENCE, Map.of("member", "M-001")),
        problem);
    assertNull(problem.withInstance(null).instance());
    assertEquals(Map.of("member", "M-002"), problem.withProperty("member", "M-002").properties());
  }

  @Test
  void writesTheMembersInOrderAndLeavesOutTheAbsentOnes() {
    var problem =
        Problem.of(HttpStatus.UNPROCESSABLE_CONTENT, null)
            .withProperty("fields", List.of("plan"))
            .withProperty("member", "M-001");
    assertEquals(
        List.of("type", "title", "status", "fields", "member"),
        List.copyOf(problem.members().keySet()));
    var full = problem.withInstance(OCCURRENCE).withType(ENROLLED);
    var expected = new LinkedHashMap<String, Object>();
    expected.put("type", "https://members.test/enrolled");
    expected.put("title", "Unprocessable Content");
    expected.put("status", 422);
    expected.put("instance", "/members/M-001");
    expected.put("fields", List.of("plan"));
    expected.put("member", "M-001");
    assertEquals(expected, full.members());
    assertEquals("detail", List.copyOf(Problem.of(410, "Gone for good").members().keySet()).get(3));
  }

  @Test
  void keepsACopyOfTheExtensionMembers() {
    // The caller changes its map through the list that holds it, after the problem is built.
    List<Map<String, Object>> given = List.of(new HashMap<>(Map.of("member", "M-001")));
    var problem = new Problem(Problem.BLANK, "Conflict", 409, null, null, given.getFirst());
    given.getFirst().put("member", "M-002");
    assertEquals(Map.of("member", "M-001"), problem.properties());
    assertThrows(UnsupportedOperationException.class, () -> problem.properties().put("other", "x"));
  }

  @Test
  void rejectsAnExtensionNamedAsAStandardMember() {
    var problem = Problem.of(HttpStatus.CONFLICT, null);
    for (var name : List.of("type", "title", "status", "detail", "instance")) {
      var standard =
          assertThrows(IllegalArgumentException.class, () -> problem.withProperty(name, "x"));
      assertEquals("A standard member, not an extension: " + name, standard.getMessage());
    }
  }

  @Test
  void rejectsAMissingExtension() {
    var problem = Problem.of(HttpStatus.CONFLICT, null);
    var noName = assertThrows(NullPointerException.class, () -> problem.withProperty(null, "x"));
    assertEquals("property name", noName.getMessage());
    var noValue =
        assertThrows(NullPointerException.class, () -> problem.withProperty("member", null));
    assertEquals("member", noValue.getMessage());
    var nullName = new HashMap<String, Object>();
    nullName.put(null, "x");
    var inMap =
        assertThrows(
            NullPointerException.class,
            () -> new Problem(Problem.BLANK, "Conflict", 409, null, null, nullName));
    assertEquals("property name", inMap.getMessage());
    assertThrows(
        NullPointerException.class,
        () -> new Problem(Problem.BLANK, "Conflict", 409, null, null, null));
    assertThrows(NullPointerException.class, () -> problem.withType(null));
  }

  @Test
  void rejectsMissingMembers() {
    var type = URI.create("https://members.test/enrolled");
    assertThrows(NullPointerException.class, () -> new Problem(null, "Enrolled", 409, null));
    assertThrows(NullPointerException.class, () -> new Problem(type, null, 409, null));
    assertThrows(NullPointerException.class, () -> Problem.of((HttpStatus) null, null));
  }
}
