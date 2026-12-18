/**
 * Coroutine extensions for [Result]: the [suspendBinding] block, and [Flow]s of results.
 *
 * @since 7
 */
@file:JvmName("ResultCoroutines")

package io.github.af2b.result.kotlin

import io.github.af2b.result.NonEmptyList
import io.github.af2b.result.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.toList

/**
 * The [binding] block for suspending code: the block may call suspending functions between its
 * [BindingScope.bind] calls.
 *
 * ```kotlin
 * suspend fun order(id: OrderId): Result<Order, OrderError> = suspendBinding {
 *   val customer = fetchCustomer(id).bind()
 *   Order(customer, fetchItems(customer).bind())
 * }
 * ```
 *
 * As in [binding], a `catch` of [Exception] or a `runCatching` around a `bind` would take the error
 * for a failure. A `bind` in a coroutine of another scope, such as one the application keeps, stops
 * that coroutine and not the block: bind in the block, or in the children of a `coroutineScope`
 * inside it, whose failure reaches the block.
 *
 * @param block the code; its value becomes the value of the success
 * @return a success with the value of the block, or the first error read by [BindingScope.bind]
 */
public suspend fun <T : Any, E : Any> suspendBinding(
  block: suspend BindingScope<E>.() -> T
): Result<T, E> {
  val scope = BindingScope<E>()
  return try {
    Result.ok(scope.block())
  } catch (stopped: BindingStop) {
    scope.errorOf(stopped)
  }
}

/**
 * Collects a flow of results into one, stopping the flow at the first error. Needs
 * `kotlinx-coroutines-core`.
 *
 * @return every value in order, or the first error
 * @receiver the flow
 */
public suspend fun <T : Any, E : Any> Flow<Result<T, E>>.combine(): Result<List<T>, E> {
  val values = ArrayList<T>()
  val error = firstOrNull { result ->
    when (result) {
      is Result.Ok<T, E> -> {
        values.add(result.value())
        false
      }
      is Result.Err<T, E> -> true
    }
  }
    ?.errorOrNull()
  return if (error == null) Result.ok(values.toList()) else Result.err(error)
}

/**
 * Collects a flow of results into one and keeps every error, as [Result.sequenceAll] does: the
 * whole flow is collected, even after an error. Needs `kotlinx-coroutines-core`.
 *
 * @return every value in order, or every error in order
 * @receiver the flow
 * @since 9
 */
public suspend fun <T : Any, E : Any> Flow<Result<T, E>>.combineAll():
  Result<List<T>, NonEmptyList<E>> = Result.sequenceAll(toList())
