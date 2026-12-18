package io.github.af2b.result.vavr;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Try;
import io.vavr.control.Validation;
import java.util.List;
import java.util.Objects;

/**
 * Converts results to and from Vavr, so that code written with Vavr and code written with {@link
 * Result} can call each other while a project moves from one to the other:
 *
 * {@snippet class=io.github.af2b.result.vavr.snippets.VavrSnippetsTest region=convert}
 *
 * <p>Vavr accepts {@code null} values and errors, a result does not: converting one throws a {@link
 * NullPointerException}.
 *
 * @since 4
 */
public final class VavrResults {

  private VavrResults() {}

  /**
   * Converts an {@code Either}: right is the success, left is the failure.
   *
   * @param either the either
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the right value as an {@code Ok}, or the left value as an {@code Err}
   * @throws NullPointerException if the held value is {@code null}
   */
  public static <T, E> Result<T, E> fromEither(Either<? extends E, ? extends T> either) {
    Objects.requireNonNull(either, "either");
    return either.isRight() ? Result.ok(either.get()) : Result.err(either.getLeft());
  }

  /**
   * Converts a result into an {@code Either}: the success goes right, the failure left.
   *
   * @param result the result
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the value as a right, or the error as a left
   */
  public static <T, E> Either<E, T> toEither(Result<? extends T, ? extends E> result) {
    Objects.requireNonNull(result, "result");
    return result.fold(Either::right, Either::left);
  }

  /**
   * Converts a {@code Try}: its failure keeps the exact throwable.
   *
   * @param attempt the try
   * @param <T> type of the value
   * @return the value as an {@code Ok}, or the cause as an {@code Err}
   * @throws NullPointerException if the value of a success is {@code null}
   */
  public static <T> Result<T, Throwable> fromTry(Try<? extends T> attempt) {
    Objects.requireNonNull(attempt, "attempt");
    return attempt.isSuccess() ? Result.ok(attempt.get()) : Result.err(attempt.getCause());
  }

  /**
   * Converts a result whose error is a throwable into a {@code Try}.
   *
   * @param result the result
   * @param <T> type of the value
   * @return a success with the value, or a failure with the error
   */
  public static <T> Try<T> toTry(Result<? extends T, ? extends Throwable> result) {
    Objects.requireNonNull(result, "result");
    return result.fold(Try::success, Try::failure);
  }

  /**
   * Converts a {@code Validation}: valid is the success, invalid the failure.
   *
   * @param validation the validation
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the valid value as an {@code Ok}, or the error as an {@code Err}
   * @throws NullPointerException if the held value is {@code null}
   */
  public static <T, E> Result<T, E> fromValidation(
      Validation<? extends E, ? extends T> validation) {
    Objects.requireNonNull(validation, "validation");
    return validation.isValid() ? Result.ok(validation.get()) : Result.err(validation.getError());
  }

  /**
   * Converts a result into a {@code Validation}.
   *
   * @param result the result
   * @param <T> type of the value
   * @param <E> type of the error
   * @return a valid value, or an invalid error
   */
  public static <T, E> Validation<E, T> toValidation(Result<? extends T, ? extends E> result) {
    Objects.requireNonNull(result, "result");
    return result.fold(Validation::valid, Validation::invalid);
  }

  /**
   * Converts a validation that Vavr combined, whose errors are a sequence, into a result that keeps
   * every error, as {@link Result#zipAll} gives:
   *
   * {@snippet class=io.github.af2b.result.vavr.snippets.VavrSnippetsTest region=combined}
   *
   * @param validation the validation, such as the one of {@code Validation.combine(...).ap(...)}
   * @param <T> type of the value
   * @param <E> type of the errors
   * @return the valid value as an {@code Ok}, or the errors, in their order, as an {@code Err}
   * @throws IllegalArgumentException if the validation is invalid without any error
   * @throws NullPointerException if the value or an error is {@code null}
   * @since 9
   */
  public static <T, E> Result<T, NonEmptyList<E>> fromCombined(
      Validation<? extends Seq<? extends E>, ? extends T> validation) {
    Objects.requireNonNull(validation, "validation");
    if (validation.isValid()) {
      return Result.ok(validation.get());
    }
    List<? extends E> errors = validation.getError().toJavaList();
    return Result.err(
        NonEmptyList.<E>from(errors)
            .orElseThrow(() -> new IllegalArgumentException("An invalid validation has no error")));
  }

  /**
   * Converts a result that keeps every error into a validation that Vavr can combine further.
   *
   * @param result the result, such as the one of {@link Result#zipAll}
   * @param <T> type of the value
   * @param <E> type of the errors
   * @return the success as a valid validation, or the errors, in their order, as an invalid one
   * @since 9
   */
  public static <T, E> Validation<Seq<E>, T> toCombined(
      Result<? extends T, ? extends NonEmptyList<? extends E>> result) {
    Objects.requireNonNull(result, "result");
    return result.fold(
        Validation::valid, errors -> Validation.invalid(io.vavr.collection.List.ofAll(errors)));
  }
}
