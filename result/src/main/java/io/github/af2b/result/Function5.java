package io.github.af2b.result;

/**
 * A function of five arguments.
 *
 * @param <A> type of the first argument
 * @param <B> type of the second argument
 * @param <C> type of the third argument
 * @param <D> type of the fourth argument
 * @param <F> type of the fifth argument
 * @param <R> type of the result
 * @since 1
 */
@FunctionalInterface
public interface Function5<A, B, C, D, F, R> {
  /**
   * Applies the function.
   *
   * @param first the first argument
   * @param second the second argument
   * @param third the third argument
   * @param fourth the fourth argument
   * @param fifth the fifth argument
   * @return the result
   */
  R apply(A first, B second, C third, D fourth, F fifth);
}
