package io.github.af2b.result.spring.batch;

/**
 * Receives each item that a step skipped because its processor returned an error, such as to write
 * the line of a file and its error to a file of rejected lines.
 *
 * @param <I> type of the item
 * @param <E> type of the error
 * @since 9
 */
@FunctionalInterface
public interface ErrorListener<I, E> {

  /**
   * Receives one skipped item, in the transaction of its chunk.
   *
   * @param item the item that the processor received
   * @param error the error that the processor returned
   * @throws Exception a failure, which fails the step
   */
  void onError(I item, E error) throws Exception;
}
