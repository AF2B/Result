/**
 * Kotlin extensions for [Result]: nullable reads, conversions with [kotlin.Result] and the
 * [binding] block.
 *
 * @since 6
 */
@file:JvmName("ResultExtensions")

package io.github.af2b.result.kotlin

import io.github.af2b.result.NonEmptyList
import io.github.af2b.result.Result

/**
 * Reads the value, or `null` on an error.
 *
 * ```kotlin
 * Result.ok<Int, String>(1).getOrNull() // 1
 * Result.err<Int, String>("x").getOrNull() // null
 * ```
 *
 * @return the value of a success, otherwise `null`
 * @receiver the result
 */
public fun <T : Any, E : Any> Result<T, E>.getOrNull(): T? =
  when (this) {
    is Result.Ok<T, E> -> value()
    is Result.Err<T, E> -> null
  }

/**
 * Reads the error, or `null` on a success.
 *
 * @return the error of a failure, otherwise `null`
 * @receiver the result
 */
public fun <T : Any, E : Any> Result<T, E>.errorOrNull(): E? =
  when (this) {
    is Result.Ok<T, E> -> null
    is Result.Err<T, E> -> error()
  }

/**
 * Turns a value that may be `null` into a result.
 *
 * ```kotlin
 * user.email.toResult { MissingEmail(user.id) }
 * ```
 *
 * @param onNull builds the error when the value is `null`; not called otherwise
 * @return a success with the value, or the error of [onNull]
 * @receiver the value, possibly `null`
 */
public fun <T : Any, E : Any> T?.toResult(onNull: () -> E): Result<T, E> =
  if (this == null) Result.err(onNull()) else Result.ok(this)

/**
 * Turns a [kotlin.Result] into a result whose error is the exception.
 *
 * A `runCatching` in a coroutine also catches the `CancellationException` that cancels it, and this
 * function keeps it as an error like any other, so the coroutine would go on as if it had not been
 * cancelled. Rethrow it before converting:
 * ```kotlin
 * runCatching { fetchPlan(id) }
 *   .onFailure { thrown -> if (thrown is CancellationException) throw thrown }
 *   .toResult()
 * ```
 *
 * @return a success with its value, or an error with its exception
 * @receiver the Kotlin result
 */
public fun <T : Any> kotlin.Result<T>.toResult(): Result<T, Throwable> =
  fold({ value -> Result.ok(value) }, { thrown -> Result.err(thrown) })

/**
 * Turns a result whose error is an exception into a [kotlin.Result].
 *
 * @return a success with its value, or a failure with its exception
 * @receiver the result
 */
public fun <T : Any, E : Throwable> Result<T, E>.toKotlinResult(): kotlin.Result<T> =
  fold({ value -> kotlin.Result.success(value) }, { thrown -> kotlin.Result.failure(thrown) })

/**
 * Turns many results into one, stopping at the first error, as [Result.sequence] does.
 *
 * @return every value in order, or the first error
 * @receiver the results
 */
public fun <T : Any, E : Any> Iterable<Result<T, E>>.combine(): Result<List<T>, E> =
  Result.sequence(this)

/**
 * Turns many results into one and keeps every error, as [Result.sequenceAll] does: use it when the
 * results do not depend on each other, such as the fields of a form.
 *
 * ```kotlin
 * listOf(parse("1"), parse("x"), parse("y")).combineAll()
 * // Err[error=NonEmptyList[head=not a number: x, tail=[not a number: y]]]
 * ```
 *
 * @return every value in order, or every error in order
 * @receiver the results
 * @since 9
 */
public fun <T : Any, E : Any> Iterable<Result<T, E>>.combineAll():
  Result<List<T>, NonEmptyList<E>> = Result.sequenceAll(this)

/**
 * Turns a sequence of results into one, stopping at the first error: the results after it are never
 * computed, so a sequence that parses the lines of a large file stops at the first bad line.
 *
 * ```kotlin
 * lines.asSequence().map(::parse).combine()
 * ```
 *
 * @return every value in order, or the first error
 * @receiver the results, computed one at a time
 * @since 9
 */
public fun <T : Any, E : Any> Sequence<Result<T, E>>.combine(): Result<List<T>, E> =
  Result.sequence(asIterable())

/**
 * Turns a sequence of results into one and keeps every error, computing every result once.
 *
 * @return every value in order, or every error in order
 * @receiver the results, computed one at a time
 * @since 9
 */
public fun <T : Any, E : Any> Sequence<Result<T, E>>.combineAll():
  Result<List<T>, NonEmptyList<E>> = Result.sequenceAll(asIterable())

/**
 * Runs code that reads results as plain values with [BindingScope.bind], and stops at the first
 * error, as the `?` operator of Rust does:
 * ```kotlin
 * val order: Result<Order, OrderError> = binding {
 *   val customer = findCustomer(id).bind()
 *   val items = findItems(customer).bind()
 *   Order(customer, items)
 * }
 * ```
 *
 * The block stops by throwing a [RuntimeException] that this function catches. A `catch` of
 * [Exception], [RuntimeException] or [Throwable] around a `bind`, or a `runCatching`, would take
 * the error for a failure: catch narrower exceptions inside the block. It runs at once, in the
 * calling thread.
 *
 * @param block the code; its value becomes the value of the success
 * @return a success with the value of the block, or the first error read by [BindingScope.bind]
 */
public fun <T : Any, E : Any> binding(block: BindingScope<E>.() -> T): Result<T, E> {
  val scope = BindingScope<E>()
  return try {
    Result.ok(scope.block())
  } catch (stopped: BindingStop) {
    scope.errorOf(stopped)
  }
}

/**
 * What [binding] gives its block: [bind] reads a result as its value.
 *
 * @param E type of the errors
 */
public class BindingScope<E : Any> internal constructor() {

  /**
   * Reads the value of a result, or stops the [binding] block with its error.
   *
   * @return the value of a success
   * @receiver the result
   */
  public fun <T : Any> Result<T, E>.bind(): T =
    fold({ value -> value }, { error -> throw BindingStop(this@BindingScope, error) })

  /**
   * Stops the [binding] block with an error unless a condition holds:
   * ```kotlin
   * ensure(member.active) { EnrollmentError.Inactive(member.id) }
   * ```
   *
   * @param condition what must hold for the block to go on
   * @param error gives the error; called only when the condition does not hold
   * @since 9
   */
  public fun ensure(condition: Boolean, error: () -> E) {
    if (!condition) throw BindingStop(this, error())
  }

  /**
   * Gives a value that is not `null`, or stops the [binding] block with an error:
   * ```kotlin
   * val plan = ensureNotNull(plans[member.planId]) { EnrollmentError.UnknownPlan(member.planId) }
   * ```
   *
   * @param value the value, which may be `null`
   * @param error gives the error; called only when the value is `null`
   * @return the value
   * @since 9
   */
  public fun <T : Any> ensureNotNull(value: T?, error: () -> E): T =
    value ?: throw BindingStop(this, error())

  // The error that stopped this scope; a stop of another scope goes on to that scope.
  internal fun <T : Any> errorOf(stopped: BindingStop): Result<T, E> {
    if (stopped.scope !== this) throw stopped
    @Suppress("UNCHECKED_CAST") // Only the bind of this scope stops it, with an error of type E.
    return Result.err(stopped.error as E)
  }
}

// Carries the error out of the block. No stack trace: it is control flow, not a failure.
internal class BindingStop(val scope: BindingScope<*>, val error: Any) :
  RuntimeException(null, null, false, false)
