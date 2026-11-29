package io.github.af2b.result;

/**
 * A function of eight arguments.
 *
 * @param <A> type of the first argument
 * @param <B> type of the second argument
 * @param <C> type of the third argument
 * @param <D> type of the fourth argument
 * @param <F> type of the fifth argument
 * @param <G> type of the sixth argument
 * @param <H> type of the seventh argument
 * @param <I> type of the eighth argument
 * @param <R> type of the result
 * @since 4
 */
@FunctionalInterface
public interface Function8<A, B, C, D, F, G, H, I, R> {
  /**
   * Applies the function.
   *
   * @param first the first argument
   * @param second the second argument
   * @param third the third argument
   * @param fourth the fourth argument
   * @param fifth the fifth argument
   * @param sixth the sixth argument
   * @param seventh the seventh argument
   * @param eighth the eighth argument
   * @return the result
   */
  R apply(A first, B second, C third, D fourth, F fifth, G sixth, H seventh, I eighth);
}
