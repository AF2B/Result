package io.github.af2b.result.kotlin

import io.github.af2b.result.NonEmptyList
import io.github.af2b.result.Result
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ResultCoroutinesTest {

  private suspend fun parse(text: String): Result<Int, String> {
    delay(1)
    return text.toIntOrNull().toResult { "not a number: $text" }
  }

  @Test
  fun suspendBindingReadsTheValues() = runBlocking {
    val sum: Result<Int, String> = suspendBinding { parse("1").bind() + parse("2").bind() }
    assertEquals(Result.ok<Int, String>(3), sum)
  }

  @Test
  fun suspendBindingStopsAtTheFirstError() = runBlocking {
    var reached = false
    val sum: Result<Int, String> = suspendBinding {
      val first = parse("x").bind()
      reached = true
      first + parse("2").bind()
    }
    assertEquals(Result.err<Int, String>("not a number: x"), sum)
    assertEquals(false, reached)
  }

  @Test
  fun aBindInAChildOfACoroutineScopeStopsTheBlock() = runBlocking {
    val sum: Result<Int, String> = suspendBinding {
      coroutineScope {
        val first = async { parse("1").bind() }
        val second = async { parse("x").bind() }
        first.await() + second.await()
      }
    }
    assertEquals(Result.err<Int, String>("not a number: x"), sum)
  }

  @Test
  fun anOuterBindLeavesTheInnerSuspendBlock() = runBlocking {
    val outer: Result<Int, String> = suspendBinding {
      val inner: Result<Int, Int> = suspendBinding<Int, Int> { parse("x").bind() }
      inner.getOrElse { 0 }
    }
    assertEquals(Result.err<Int, String>("not a number: x"), outer)
  }

  @Test
  fun otherExceptionsPassThrough() {
    assertThrows(IllegalStateException::class.java) {
      runBlocking { suspendBinding<Int, String> { throw IllegalStateException("boom") } }
    }
  }

  @Test
  fun combinesAFlow() = runBlocking {
    assertEquals(
      Result.ok<List<Int>, String>(listOf(1, 2)),
      flowOf(Result.ok<Int, String>(1), Result.ok(2)).combine(),
    )
    assertEquals(Result.ok<List<Int>, String>(listOf()), flowOf<Result<Int, String>>().combine())
  }

  @Test
  fun combinesAFlowThatSuspends() = runBlocking {
    val results = flow {
      for (index in 1..2) {
        delay(1)
        emit(Result.ok<Int, String>(index))
      }
    }
    assertEquals(Result.ok<List<Int>, String>(listOf(1, 2)), results.combine())
  }

  @Test
  fun stopsTheFlowAtTheFirstError() = runBlocking {
    val emitted = mutableListOf<Int>()
    val results = flow {
      for (index in 1..3) {
        emitted.add(index)
        emit(if (index == 2) Result.err<Int, String>("refused $index") else Result.ok(index))
      }
    }
    assertEquals(Result.err<List<Int>, String>("refused 2"), results.combine())
    assertEquals(listOf(1, 2), emitted)
  }

  @Test
  fun combinesAFlowKeepingEveryError() = runBlocking {
    val emitted = mutableListOf<Int>()
    val results = flow {
      for (index in 1..3) {
        emitted.add(index)
        emit(if (index == 1) Result.ok(index) else Result.err<Int, String>("refused $index"))
      }
    }
    assertEquals(
      Result.err<List<Int>, NonEmptyList<String>>(NonEmptyList.of("refused 2", "refused 3")),
      results.combineAll(),
    )
    assertEquals(listOf(1, 2, 3), emitted)
    assertEquals(
      Result.ok<List<Int>, NonEmptyList<String>>(listOf(1, 2)),
      flowOf(Result.ok<Int, String>(1), Result.ok(2)).combineAll(),
    )
  }
}
