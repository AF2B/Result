package io.github.af2b.result;

/**
 * A function of three arguments.
 *
 * @param <A> type of the first argument
 * @param <B> type of the second argument
 * @param <C> type of the third argument
 * @param <R> type of the result
 * @since 1
 */
@FunctionalInterface
public interface Function3<A, B, C, R> {
  /**
   * Applies the function.
   *
   * @param first the first argument
   * @param second the second argument
   * @param third the third argument
   * @return the result
   */
  R apply(A first, B second, C third);
}
