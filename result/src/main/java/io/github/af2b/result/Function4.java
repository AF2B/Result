package io.github.af2b.result;

/**
 * A function of four arguments.
 *
 * @param <A> type of the first argument
 * @param <B> type of the second argument
 * @param <C> type of the third argument
 * @param <D> type of the fourth argument
 * @param <R> type of the result
 * @since 1
 */
@FunctionalInterface
public interface Function4<A, B, C, D, R> {
  /**
   * Applies the function.
   *
   * @param first the first argument
   * @param second the second argument
   * @param third the third argument
   * @param fourth the fourth argument
   * @return the result
   */
  R apply(A first, B second, C third, D fourth);
}
