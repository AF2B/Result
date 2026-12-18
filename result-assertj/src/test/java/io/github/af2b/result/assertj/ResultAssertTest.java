package io.github.af2b.result.assertj;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.presentation.Representation;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ResultAssertTest {

  private static final int VALUE = 7;
  private static final int OTHER_VALUE = 8;
  private static final String FAILURE = "failure";
  private static final String OTHER_FAILURE = "other";

  private final Result<Integer, String> success = Result.ok(VALUE);
  private final Result<Integer, String> failure = Result.err(FAILURE);

  @Test
  void passesOnTheExpectedCase() {
    ResultAssert<Integer, String> onSuccess = ResultAssert.assertThat(success);
    ResultAssert<Integer, String> onFailure = ResultAssert.assertThat(failure);

    assertSame(onSuccess, onSuccess.isOk());
    assertSame(onSuccess, onSuccess.hasValue(VALUE));
    assertSame(onFailure, onFailure.isErr());
    assertSame(onFailure, onFailure.hasError(FAILURE));
  }

  @Test
  void failsOnTheOtherCaseAndShowsTheResult() {
    AssertionError notOk =
        assertThrows(AssertionError.class, () -> ResultAssert.assertThat(failure).isOk());
    AssertionError notErr =
        assertThrows(AssertionError.class, () -> ResultAssert.assertThat(success).isErr());

    assertEquals(
        String.format("%nExpecting a success but was:%n  Err[error=failure]"), notOk.getMessage());
    assertEquals(
        String.format("%nExpecting a failure but was:%n  Ok[value=7]"), notErr.getMessage());
    assertThrows(AssertionError.class, () -> ResultAssert.assertThat(failure).hasValue(VALUE));
    assertThrows(AssertionError.class, () -> ResultAssert.assertThat(success).hasError(FAILURE));
  }

  @Test
  void failsOnAnotherValueOrError() {
    AssertionError value =
        assertThrows(
            AssertionError.class, () -> ResultAssert.assertThat(success).hasValue(OTHER_VALUE));
    AssertionError error =
        assertThrows(
            AssertionError.class, () -> ResultAssert.assertThat(failure).hasError(OTHER_FAILURE));

    assertEquals(
        String.format("%nExpecting the value:%n  7%nto be:%n  8%nbut it was not"),
        value.getMessage());
    assertEquals(
        String.format("%nExpecting the error:%n  \"failure\"%nto be:%n  \"other\"%nbut it was not"),
        error.getMessage());
  }

  sealed interface MemberError {
    record NotFound(String id) implements MemberError {}

    record Enrolled(String id) implements MemberError {}
  }

  @Test
  void checksTheCaseOfAnError() {
    var notFound = Result.<Integer, MemberError>err(new MemberError.NotFound("M-999"));
    var onFailure = ResultAssert.assertThat(notFound);
    assertSame(onFailure, onFailure.hasErrorInstanceOf(MemberError.NotFound.class));
    assertSame(onFailure, onFailure.hasErrorInstanceOf(MemberError.class));
    AssertionError other =
        assertThrows(
            AssertionError.class, () -> onFailure.hasErrorInstanceOf(MemberError.Enrolled.class));
    assertEquals(
        String.format(
            "%nExpecting the error:%n  NotFound[id=M-999]%nto be an instance of:%n  %s%nbut it"
                + " was not",
            MemberError.Enrolled.class.getName()),
        other.getMessage());
    AssertionError notErr =
        assertThrows(
            AssertionError.class,
            () ->
                ResultAssert.assertThat(Result.<Integer, MemberError>ok(VALUE))
                    .hasErrorInstanceOf(MemberError.NotFound.class));
    assertEquals(
        String.format("%nExpecting a failure but was:%n  Ok[value=7]"), notErr.getMessage());
    assertThrows(NullPointerException.class, () -> onFailure.hasErrorInstanceOf(null));
  }

  @Test
  void checksTheErrorInsideEveryContext() {
    var missing = new MemberError.NotFound("M-999");
    var nested =
        Result.<Integer, MemberError>err(missing).context("loading member").context("enrolling");
    var onNested = ResultAssert.assertThat(nested);
    assertSame(onNested, onNested.hasRootError(missing));
    var plain = ResultAssert.assertThat(Result.<Integer, MemberError>err(missing));
    assertSame(plain, plain.hasRootError(missing));

    AssertionError other =
        assertThrows(
            AssertionError.class, () -> onNested.hasRootError(new MemberError.Enrolled("M-999")));
    assertEquals(
        String.format(
            "%nExpecting the error inside every context of:%n  %s%nto be:%n  Enrolled[id=M-999]"
                + "%nbut it was:%n  NotFound[id=M-999]",
            nested.errorOptional().orElseThrow()),
        other.getMessage());
    AssertionError notErr =
        assertThrows(
            AssertionError.class,
            () ->
                ResultAssert.assertThat(Result.<Integer, MemberError>ok(VALUE))
                    .hasRootError(missing));
    assertEquals(
        String.format("%nExpecting a failure but was:%n  Ok[value=7]"), notErr.getMessage());
    assertThrows(NullPointerException.class, () -> onNested.hasRootError(null));
  }

  @Test
  void checksTheFieldsOfTheErrorInsideEveryContext() {
    var nested =
        Result.<Integer, MemberError>err(new MemberError.NotFound("M-999")).context("loading");
    var onNested = ResultAssert.assertThat(nested);
    var seen = new ArrayList<String>();
    assertSame(
        onNested,
        onNested.hasRootErrorSatisfying(MemberError.NotFound.class, error -> seen.add(error.id())));
    assertEquals(List.of("M-999"), seen);

    AssertionError other =
        assertThrows(
            AssertionError.class,
            () ->
                onNested.hasRootErrorSatisfying(MemberError.Enrolled.class, error -> seen.clear()));
    assertEquals(
        String.format(
            "%nExpecting the error inside every context of:%n  %s%nto be an instance of:%n  %s%nbut"
                + " it was:%n  NotFound[id=M-999]",
            nested.errorOptional().orElseThrow(), MemberError.Enrolled.class.getName()),
        other.getMessage());
    assertEquals(List.of("M-999"), seen);
    assertThrows(
        NullPointerException.class, () -> onNested.hasRootErrorSatisfying(null, error -> {}));
    assertThrows(
        NullPointerException.class,
        () -> onNested.hasRootErrorSatisfying(MemberError.NotFound.class, null));
  }

  @Test
  void checksTheFieldsOfOneCaseOfTheError() {
    var notFound = Result.<Integer, MemberError>err(new MemberError.NotFound("M-999"));
    var onFailure = ResultAssert.assertThat(notFound);
    var seen = new ArrayList<String>();
    assertSame(
        onFailure,
        onFailure.hasErrorSatisfying(MemberError.NotFound.class, error -> seen.add(error.id())));
    assertEquals(List.of("M-999"), seen);
    AssertionError other =
        assertThrows(
            AssertionError.class,
            () -> onFailure.hasErrorSatisfying(MemberError.Enrolled.class, error -> seen.add("")));
    assertTrue(other.getMessage().contains("to be an instance of"));
    assertEquals(List.of("M-999"), seen);
    AssertionError notErr =
        assertThrows(
            AssertionError.class,
            () ->
                ResultAssert.assertThat(Result.<Integer, MemberError>ok(VALUE))
                    .hasErrorSatisfying(MemberError.NotFound.class, error -> seen.add("")));
    assertEquals(
        String.format("%nExpecting a failure but was:%n  Ok[value=7]"), notErr.getMessage());
    assertThrows(
        NullPointerException.class,
        () -> onFailure.hasErrorSatisfying(MemberError.NotFound.class, null));
    assertThrows(
        NullPointerException.class,
        () -> onFailure.hasErrorSatisfying((Class<MemberError.NotFound>) null, error -> {}));
  }

  @Test
  void comparesArraysElementByElement() {
    var bytes = Result.<byte[], int[]>ok(new byte[] {1, 2});
    var codes = Result.<byte[], int[]>err(new int[] {3, 4});

    ResultAssert.assertThat(bytes).hasValue(new byte[] {1, 2});
    ResultAssert.assertThat(codes).hasError(new int[] {3, 4});
    AssertionError value =
        assertThrows(
            AssertionError.class, () -> ResultAssert.assertThat(bytes).hasValue(new byte[] {1}));
    AssertionError error =
        assertThrows(
            AssertionError.class, () -> ResultAssert.assertThat(codes).hasError(new int[] {3}));

    assertEquals(
        String.format("%nExpecting the value:%n  [1, 2]%nto be:%n  [1]%nbut it was not"),
        value.getMessage());
    assertEquals(
        String.format("%nExpecting the error:%n  [3, 4]%nto be:%n  [3]%nbut it was not"),
        error.getMessage());
  }

  @Test
  void runsTheRequirementsOnTheMatchingSideOnly() {
    var seen = new ArrayList<Object>();
    ResultAssert<Integer, String> onSuccess = ResultAssert.assertThat(success);
    ResultAssert<Integer, String> onFailure = ResultAssert.assertThat(failure);

    assertSame(onSuccess, onSuccess.hasValueSatisfying(seen::add));
    assertSame(onFailure, onFailure.hasErrorSatisfying(seen::add));
    assertThrows(AssertionError.class, () -> onSuccess.hasErrorSatisfying(seen::add));
    assertThrows(AssertionError.class, () -> onFailure.hasValueSatisfying(seen::add));

    assertEquals(List.of(VALUE, FAILURE), seen);
  }

  @Test
  void movesOnToTheMatchingSide() {
    ResultAssert.assertThat(success).extractingValue().isEqualTo(VALUE);
    ResultAssert.assertThat(failure)
        .extractingError()
        .isInstanceOf(String.class)
        .isEqualTo(FAILURE);

    AssertionError notOk =
        assertThrows(
            AssertionError.class, () -> ResultAssert.assertThat(failure).extractingValue());
    AssertionError notErr =
        assertThrows(
            AssertionError.class, () -> ResultAssert.assertThat(success).extractingError());
    AssertionError otherError =
        assertThrows(
            AssertionError.class,
            () -> ResultAssert.assertThat(failure).extractingError().isEqualTo(OTHER_FAILURE));

    assertEquals(
        String.format("%nExpecting a success but was:%n  Err[error=failure]"), notOk.getMessage());
    assertEquals(
        String.format("%nExpecting a failure but was:%n  Ok[value=7]"), notErr.getMessage());
    assertTrue(otherError.getMessage().contains("\"failure\""), otherError.getMessage());
  }

  @Test
  void showsTheSideAsTheResultAssertionsDo() {
    var bracketed =
        new Representation() {
          @Override
          public String toStringOf(@Nullable Object object) {
            return "<" + object + ">";
          }

          @Override
          public String unambiguousToStringOf(@Nullable Object object) {
            return toStringOf(object);
          }
        };
    AssertionError otherValue =
        assertThrows(
            AssertionError.class,
            () ->
                ResultAssert.assertThat(success)
                    .withRepresentation(bracketed)
                    .extractingValue()
                    .isEqualTo(OTHER_VALUE));

    assertTrue(otherValue.getMessage().contains("<7>"), otherValue.getMessage());
  }

  @Test
  void failsOnANullResult() {
    assertThrows(AssertionError.class, () -> ResultAssert.<Integer, String>assertThat(null).isOk());
    assertThrows(
        AssertionError.class, () -> ResultAssert.<Integer, String>assertThat(null).isErr());
  }

  @Test
  void rejectsNullExpectations() {
    assertThrows(NullPointerException.class, () -> ResultAssert.assertThat(success).hasValue(null));
    assertThrows(NullPointerException.class, () -> ResultAssert.assertThat(failure).hasError(null));
    assertThrows(
        NullPointerException.class,
        () -> ResultAssert.assertThat(success).hasValueSatisfying(null));
    assertThrows(
        NullPointerException.class,
        () -> ResultAssert.assertThat(failure).hasErrorSatisfying(null));
  }
}
