package io.github.af2b.result.assertj;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.util.Objects;
import java.util.function.Consumer;
import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.ObjectAssert;

/**
 * Assertions on a {@link Result}, in the AssertJ style:
 *
 * {@snippet class=io.github.af2b.result.assertj.snippets.AssertjSnippetsTest region=assertions}
 *
 * <p>Each check fails with a message that shows the whole result, so a failure shows the error that
 * was not expected.
 *
 * @param <T> type of the value
 * @param <E> type of the error
 * @since 3
 */
public final class ResultAssert<T, E> extends AbstractAssert<ResultAssert<T, E>, Result<T, E>> {

  private static final String EXPECTED_OK = "%nExpecting a success but was:%n  %s";
  private static final String EXPECTED_ERR = "%nExpecting a failure but was:%n  %s";
  private static final String EXPECTED_VALUE =
      "%nExpecting the value:%n  %s%nto be:%n  %s%nbut it was not";
  private static final String EXPECTED_ERROR =
      "%nExpecting the error:%n  %s%nto be:%n  %s%nbut it was not";
  private static final String EXPECTED_ERROR_TYPE =
      "%nExpecting the error:%n  %s%nto be an instance of:%n  %s%nbut it was not";
  private static final String EXPECTED_ROOT_ERROR =
      "%nExpecting the error inside every context of:%n  %s%nto be:%n  %s%nbut it was:%n  %s";
  private static final String EXPECTED_ROOT_ERROR_TYPE =
      "%nExpecting the error inside every context of:%n  %s%nto be an instance of:%n  %s%nbut it"
          + " was:%n  %s";

  private ResultAssert(Result<T, E> actual) {
    super(actual, ResultAssert.class);
  }

  /**
   * Starts the assertions on a result.
   *
   * @param actual the result to check
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the assertions
   */
  public static <T, E> ResultAssert<T, E> assertThat(Result<T, E> actual) {
    return new ResultAssert<>(actual);
  }

  /**
   * Checks that the result is a success.
   *
   * @return these assertions
   */
  public ResultAssert<T, E> isOk() {
    valueOrFail();
    return this;
  }

  /**
   * Checks that the result is a failure.
   *
   * @return these assertions
   */
  public ResultAssert<T, E> isErr() {
    errorOrFail();
    return this;
  }

  /**
   * Checks that the result is a success with the given value.
   *
   * @param expected the value, compared with {@code equals}, or element by element for arrays as
   *     AssertJ does
   * @return these assertions
   */
  public ResultAssert<T, E> hasValue(T expected) {
    Objects.requireNonNull(expected, "expected");
    T value = valueOrFail();
    if (!Objects.deepEquals(value, expected)) {
      throw failure(EXPECTED_VALUE, shown(value), shown(expected));
    }
    return this;
  }

  /**
   * Checks that the result is a failure with the given error.
   *
   * @param expected the error, compared with {@code equals}, or element by element for arrays as
   *     AssertJ does
   * @return these assertions
   */
  public ResultAssert<T, E> hasError(E expected) {
    Objects.requireNonNull(expected, "expected");
    E error = errorOrFail();
    if (!Objects.deepEquals(error, expected)) {
      throw failure(EXPECTED_ERROR, shown(error), shown(expected));
    }
    return this;
  }

  /**
   * Checks that the result is a failure whose error is an instance of a type, such as one case of a
   * sealed interface of errors, whatever its fields hold.
   *
   * @param type the type of the error, subtypes included
   * @return these assertions
   * @since 9
   */
  public ResultAssert<T, E> hasErrorInstanceOf(Class<? extends E> type) {
    Objects.requireNonNull(type, "type");
    E error = errorOrFail();
    if (!type.isInstance(error)) {
      throw failure(EXPECTED_ERROR_TYPE, shown(error), type.getName());
    }
    return this;
  }

  /**
   * Checks that the result is a success, then runs more assertions on the value.
   *
   * @param requirements the assertions on the value
   * @return these assertions
   */
  public ResultAssert<T, E> hasValueSatisfying(Consumer<? super T> requirements) {
    Objects.requireNonNull(requirements, "requirements");
    requirements.accept(valueOrFail());
    return this;
  }

  /**
   * Checks that the result is a failure, then runs more assertions on the error.
   *
   * @param requirements the assertions on the error
   * @return these assertions
   */
  public ResultAssert<T, E> hasErrorSatisfying(Consumer<? super E> requirements) {
    Objects.requireNonNull(requirements, "requirements");
    requirements.accept(errorOrFail());
    return this;
  }

  /**
   * Checks that the result is a failure whose error is an instance of a type, such as one case of a
   * sealed interface of errors, then runs more assertions on the error as that type, without a
   * cast.
   *
   * @param type the type of the error, subtypes included
   * @param requirements the assertions on the error of that type
   * @param <C> the type of the error
   * @return these assertions
   * @since 9
   */
  public <C extends E> ResultAssert<T, E> hasErrorSatisfying(
      Class<C> type, Consumer<? super C> requirements) {
    Objects.requireNonNull(requirements, "requirements");
    hasErrorInstanceOf(type);
    requirements.accept(type.cast(actual.errorOptional().orElseThrow()));
    return this;
  }

  /**
   * Checks that the result is a failure whose error, inside every {@link ErrorContext} that wraps
   * it, is the given one, whatever steps the contexts name. An error without a context is its own
   * root.
   *
   * @param expected the error inside the contexts, compared with {@code equals}, or element by
   *     element for arrays as AssertJ does
   * @return these assertions
   * @since 9
   */
  public ResultAssert<T, E> hasRootError(Object expected) {
    Objects.requireNonNull(expected, "expected");
    E error = errorOrFail();
    Object root = ErrorContext.rootOf(error);
    if (!Objects.deepEquals(root, expected)) {
      throw failure(EXPECTED_ROOT_ERROR, shown(error), shown(expected), shown(root));
    }
    return this;
  }

  /**
   * Checks that the result is a failure whose error, inside every {@link ErrorContext} that wraps
   * it, is an instance of a type, then runs more assertions on that error as that type.
   *
   * @param type the type of the error inside the contexts, subtypes included
   * @param requirements the assertions on that error
   * @param <C> the type of the error inside the contexts
   * @return these assertions
   * @since 9
   */
  public <C> ResultAssert<T, E> hasRootErrorSatisfying(
      Class<C> type, Consumer<? super C> requirements) {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(requirements, "requirements");
    E error = errorOrFail();
    Object root = ErrorContext.rootOf(error);
    if (!type.isInstance(root)) {
      throw failure(EXPECTED_ROOT_ERROR_TYPE, shown(error), type.getName(), shown(root));
    }
    requirements.accept(type.cast(root));
    return this;
  }

  /**
   * Checks that the result is a success, then moves on to assertions on its value, which show it as
   * these assertions do.
   *
   * @return the assertions on the value
   * @since 8
   */
  public ObjectAssert<T> extractingValue() {
    return new ObjectAssert<>(valueOrFail()).withRepresentation(info.representation());
  }

  /**
   * Checks that the result is a failure, then moves on to assertions on its error, which show it as
   * these assertions do.
   *
   * @return the assertions on the error
   * @since 8
   */
  public ObjectAssert<E> extractingError() {
    return new ObjectAssert<>(errorOrFail()).withRepresentation(info.representation());
  }

  // The value of a success; fails the assertion on anything else.
  private T valueOrFail() {
    isNotNull();
    return actual.fold(
        value -> value,
        error -> {
          throw failure(EXPECTED_OK, shown(actual));
        });
  }

  // The error of a failure; fails the assertion on anything else.
  private E errorOrFail() {
    isNotNull();
    return actual.fold(
        value -> {
          throw failure(EXPECTED_ERR, shown(actual));
        },
        error -> error);
  }

  // Writes an object as the other AssertJ messages do: strings quoted, for instance.
  private String shown(Object content) {
    return info.representation().toStringOf(content);
  }
}
