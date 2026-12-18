# Kotlin

`result-kotlin` adds extensions for Kotlin 2.3 and newer, so Kotlin code reads results the way it reads nullable values.

```kotlin
implementation("io.github.af2b:result-kotlin:9")
```

## binding

Inside a `binding` block, `bind` gives the value of a result or leaves the block with its error:

```kotlin
val order: Result<Order, OrderError> = binding {
  val customer = findCustomer(id).bind()
  val items = findItems(customer).bind()
  Order(customer, items)
}
```

`ensure` leaves the block with an error when a condition does not hold, and `ensureNotNull` gives a value that is not `null` or leaves with an error:

```kotlin
val enrollment: Result<Enrollment, EnrollmentError> = binding {
  val member = findMember(id).bind()
  ensure(member.active) { EnrollmentError.Inactive(member.id) }
  val plan = ensureNotNull(plans[member.planId]) { EnrollmentError.UnknownPlan(member.planId) }
  Enrollment(member, plan)
}
```

`bind` leaves the block by throwing an exception that `binding` catches. Inside the block, catch only the exceptions you expect: a `catch (e: Exception)` or a `runCatching` around a `bind` would take the error for a failure.

## Nullable values and kotlin.Result

```kotlin
val email: String? = findEmail(id).getOrNull()
val parsed: Result<Int, String> =
  text.toIntOrNull().toResult { "not a number: $text" }
```

`toKotlinResult` and `toResult` convert to and from `kotlin.Result`. In a coroutine, a `runCatching` also catches the `CancellationException` that cancels it, and `toResult` would keep it as an ordinary error: rethrow it first, with `.onFailure { thrown -> if (thrown is CancellationException) throw thrown }`. `combine` turns a list of results into one and stops at the first error; `combineAll` keeps every error in a `NonEmptyList`. Both work on a `Sequence` too: `lines.asSequence().map(::parse).combine()` stops reading at the first bad line, without computing the rest.

## Coroutines

`suspendBinding` lets the block call suspending functions:

```kotlin
suspend fun order(id: OrderId): Result<Order, OrderError> = suspendBinding {
  val customer = fetchCustomer(id).bind()
  Order(customer, fetchItems(customer).bind())
}
```

`combine` on a `Flow` of results collects the values and stops the flow at the first error; `combineAll` collects the whole flow and keeps every error. It needs `kotlinx-coroutines-core`, which the module does not bring.

## No content

In Kotlin, `Unit` is `kotlin.Unit`. The integrations answer `204 No Content` only for the `Unit` of this library, and write any other value, `kotlin.Unit` too, as the body. Import it under another name, so the two never mix:

```kotlin
import io.github.af2b.result.Unit as NoContent

fun remove(id: String): Result<NoContent, MemberError> =
  members.remove(id).map { NoContent.INSTANCE }
```
