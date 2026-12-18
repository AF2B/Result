# Kotlin

`result-kotlin` adds extensions for Kotlin 2.3 and newer, so Kotlin code reads results the way it reads nullable values.

```kotlin
implementation("io.github.af2b:result-kotlin:8")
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

`bind` leaves the block by throwing an exception that `binding` catches. Inside the block, catch only the exceptions you expect: a `catch (e: Exception)` or a `runCatching` around a `bind` would take the error for a failure.

## Nullable values and kotlin.Result

```kotlin
val email: String? = findEmail(id).getOrNull()
val parsed: Result<Int, String> =
  text.toIntOrNull().toResult { "not a number: $text" }
```

`toKotlinResult` and `toResult` convert to and from `kotlin.Result`. `combine` turns a list of results into one and stops at the first error; `combineAll` keeps every error in a `NonEmptyList`.

## Coroutines

`suspendBinding` lets the block call suspending functions:

```kotlin
suspend fun order(id: OrderId): Result<Order, OrderError> = suspendBinding {
  val customer = fetchCustomer(id).bind()
  Order(customer, fetchItems(customer).bind())
}
```

`combine` on a `Flow` of results collects the values and stops the flow at the first error; `combineAll` collects the whole flow and keeps every error. It needs `kotlinx-coroutines-core`, which the module does not bring.
