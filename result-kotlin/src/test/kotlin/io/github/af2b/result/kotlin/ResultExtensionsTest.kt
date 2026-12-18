package io.github.af2b.result.kotlin

import io.github.af2b.result.NonEmptyList
import io.github.af2b.result.Result
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test

class ResultExtensionsTest {

  private val success: Result<Int, String> = Result.ok(7)
  private val failure: Result<Int, String> = Result.err("broken")

  private fun parse(text: String): Result<Int, String> =
    text.toIntOrNull().toResult { "not a number: $text" }

  @Test
  fun readsTheValueOrNull() {
    assertEquals(7, success.getOrNull())
    assertNull(failure.getOrNull())
  }

  @Test
  fun readsTheErrorOrNull() {
    assertEquals("broken", failure.errorOrNull())
    assertNull(success.errorOrNull())
  }

  @Test
  fun turnsANullableValueIntoAResult() {
    assertEquals(Result.ok<Int, String>(42), parse("42"))
    assertEquals(Result.err<Int, String>("not a number: x"), parse("x"))
    assertEquals(Result.ok<String, String>("set"), "set".toResult<String, String> { fail() })
  }

  @Test
  fun convertsWithKotlinResult() {
    val thrown = IllegalStateException("boom")
    assertEquals(Result.ok<Int, Throwable>(1), kotlin.Result.success(1).toResult())
    assertEquals(Result.err<Int, Throwable>(thrown), kotlin.Result.failure<Int>(thrown).toResult())

    assertEquals(
      kotlin.Result.success(1),
      Result.ok<Int, IllegalStateException>(1).toKotlinResult(),
    )
    assertSame(
      thrown,
      Result.err<Int, IllegalStateException>(thrown).toKotlinResult().exceptionOrNull(),
    )
  }

  @Test
  fun combinesManyResults() {
    assertEquals(
      Result.ok<List<Int>, String>(listOf(1, 2)),
      listOf(parse("1"), parse("2")).combine(),
    )
    assertEquals(
      Result.err<List<Int>, String>("not a number: x"),
      listOf(parse("1"), parse("x"), parse("y")).combine(),
    )
  }

  @Test
  fun combinesManyResultsKeepingEveryError() {
    assertEquals(
      Result.ok<List<Int>, NonEmptyList<String>>(listOf(1, 2)),
      listOf(parse("1"), parse("2")).combineAll(),
    )
    assertEquals(
      Result.err<List<Int>, NonEmptyList<String>>(
        NonEmptyList.of("not a number: x", "not a number: y")
      ),
      listOf(parse("1"), parse("x"), parse("y")).combineAll(),
    )
    assertEquals(
      Result.ok<List<Int>, NonEmptyList<String>>(listOf()),
      listOf<Result<Int, String>>().combineAll(),
    )
  }

  @Test
  fun bindingReadsTheValues() {
    val sum: Result<Int, String> = binding { parse("1").bind() + parse("2").bind() }
    assertEquals(Result.ok<Int, String>(3), sum)
  }

  @Test
  fun bindingStopsAtTheFirstError() {
    var reached = false
    val sum: Result<Int, String> = binding {
      val first = parse("x").bind()
      reached = true
      first + parse("y").bind()
    }
    assertEquals(Result.err<Int, String>("not a number: x"), sum)
    assertEquals(false, reached)
  }

  @Test
  fun anInnerBindingDoesNotStopTheOuterOne() {
    val outer: Result<Result<Int, String>, String> = binding {
      val inner: Result<Int, String> = binding { parse("x").bind() }
      inner
    }
    assertEquals(Result.ok<Result<Int, String>, String>(Result.err("not a number: x")), outer)
  }

  @Test
  fun anOuterBindLeavesTheInnerBlock() {
    val outer: Result<Int, String> = binding {
      val inner: Result<Int, Int> = binding<Int, Int> { parse("x").bind() }
      inner.getOrElse { 0 }
    }
    assertEquals(Result.err<Int, String>("not a number: x"), outer)
  }

  @Test
  fun otherExceptionsPassThrough() {
    assertThrows(IllegalStateException::class.java) {
      binding<Int, String> { throw IllegalStateException("boom") }
    }
  }
}
