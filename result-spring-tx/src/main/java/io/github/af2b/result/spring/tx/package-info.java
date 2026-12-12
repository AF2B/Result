/**
 * Spring transactions that roll back when a method returns an error: {@link
 * io.github.af2b.result.spring.tx.ResultRollbackAdvisor} for {@code @Transactional} methods, and
 * {@link io.github.af2b.result.spring.tx.ResultTransactions} for programmatic transactions.
 *
 * @since 7
 */
@CheckReturnValue
@NullMarked
package io.github.af2b.result.spring.tx;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.NullMarked;
