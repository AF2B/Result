package io.github.af2b.result.errorprone;

import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

class IgnoredResultTest {

  private final CompilationTestHelper compiler =
      CompilationTestHelper.newInstance(IgnoredResult.class, getClass());

  @Test
  void reportsAnIgnoredResultOfTheApplication() {
    compiler
        .addSourceLines(
            "Members.java",
            "import io.github.af2b.result.Result;",
            "class Members {",
            "  @Deprecated",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  Result.Ok<String, String> saved(String member) {",
            "    return new Result.Ok<>(member);",
            "  }",
            "  void enroll(String member) {",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    save(member);",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    this.saved(member);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void reportsALambdaOrAMethodReferenceThatDropsTheResult() {
    compiler
        .addSourceLines(
            "Members.java",
            "import io.github.af2b.result.Result;",
            "import java.util.List;",
            "class Members {",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  interface Task { boolean equals(Object other); void run(); }",
            "  void enroll(List<String> members) {",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    members.forEach(member -> save(member));",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    members.forEach(this::save);",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    Runnable later = () -> save(\"M-001\");",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    Task task = () -> save(\"M-002\");",
            "    members.forEach(member -> { var saved = save(member); });",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void reportsAStageOfAResultThatIsIgnored() {
    compiler
        .addSourceLines(
            "Members.java",
            "import io.github.af2b.result.Result;",
            "import java.util.List;",
            "import java.util.concurrent.CompletableFuture;",
            "import java.util.concurrent.CompletionStage;",
            "class Members {",
            "  CompletionStage<Result<String, String>> saveLater(String member) {",
            "    return CompletableFuture.completedFuture(Result.ok(member));",
            "  }",
            "  CompletionStage<String> touchLater(String member) {",
            "    return CompletableFuture.completedFuture(member);",
            "  }",
            "  @SuppressWarnings(\"rawtypes\")",
            "  CompletionStage rawLater(String member) {",
            "    return CompletableFuture.completedFuture(member);",
            "  }",
            "  void enroll(List<String> members) {",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    saveLater(\"M-001\");",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    members.forEach(this::saveLater);",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    members.forEach(member -> saveLater(member));",
            "    touchLater(\"M-001\");",
            "    rawLater(\"M-001\");",
            "    var later = saveLater(\"M-002\");",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void ignoresALambdaOrAMethodReferenceThatGivesTheResult() {
    compiler
        .addSourceLines(
            "Members.java",
            "import com.google.errorprone.annotations.CanIgnoreReturnValue;",
            "import io.github.af2b.result.Result;",
            "import java.util.Comparator;",
            "import java.util.List;",
            "import java.util.function.Function;",
            "class Members {",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  @CanIgnoreReturnValue",
            "  Result<String, String> touch(String member) { return Result.ok(member); }",
            "  void enroll(List<String> members, Comparator<String> order) {",
            "    Function<String, Result<String, String>> saving = this::save;",
            "    members.stream().map(member -> save(member)).toList();",
            "    members.forEach(this::touch);",
            "    members.forEach(member -> touch(member));",
            "    members.forEach(String::trim);",
            "    members.sort(order);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void ignoresAResultThatIsRead() {
    compiler
        .addSourceLines(
            "Members.java",
            "import io.github.af2b.result.Result;",
            "import java.util.function.Supplier;",
            "class Members {",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  String count() { return \"1\"; }",
            "  Result<String, String> enroll(String member) {",
            "    var saved = save(member);",
            "    Supplier<Result<String, String>> later = () -> save(member);",
            "    count();",
            "    new StringBuilder();",
            "    return saved.flatMap(this::save);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void leavesToErrorProneTheMethodsItAlreadyReports() {
    compiler
        .addSourceLines(
            "Members.java",
            "import com.google.errorprone.annotations.CheckReturnValue;",
            "import io.github.af2b.result.Result;",
            "class Members {",
            "  @CheckReturnValue",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  @CheckReturnValue",
            "  static class Store {",
            "    Result<String, String> put(String member) { return Result.ok(member); }",
            "  }",
            "  @SuppressWarnings(\"CheckReturnValue\")",
            "  void enroll(String member, Result<String, String> given) {",
            "    save(member);",
            "    new Store().put(member);",
            "    Result.ok(member);",
            "    given.map(String::trim);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void ignoresAMethodThatMayBeIgnored() {
    compiler
        .addSourceLines(
            "Members.java",
            "import com.google.errorprone.annotations.CanIgnoreReturnValue;",
            "import io.github.af2b.result.Result;",
            "class Members {",
            "  @CanIgnoreReturnValue",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  void enroll(String member) {",
            "    save(member);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void ignoresACallVerifiedOrStubbedThroughMockito() {
    compiler
        .addSourceLines(
            "org/mockito/stubbing/Stubber.java",
            "package org.mockito.stubbing;",
            "public class Stubber {",
            "  public <T> T when(T mock) { return mock; }",
            "}")
        .addSourceLines(
            "org/mockito/Mockito.java",
            "package org.mockito;",
            "import org.mockito.stubbing.Stubber;",
            "public class Mockito {",
            "  public static <T> T verify(T mock) { return mock; }",
            "  public static Stubber doReturn(Object value) { return new Stubber(); }",
            "}")
        .addSourceLines(
            "org/mockitoish/Spy.java",
            "package org.mockitoish;",
            "public class Spy {",
            "  public static <T> T watch(T mock) { return mock; }",
            "}")
        .addSourceLines(
            "Members.java",
            "import static org.mockito.Mockito.doReturn;",
            "import static org.mockito.Mockito.verify;",
            "import io.github.af2b.result.Result;",
            "class Members {",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  Members self() { return this; }",
            "  void check(Members members) {",
            "    verify(members).save(\"M-001\");",
            "    doReturn(Result.ok(\"M-001\")).when(members).save(\"M-001\");",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    members.self().save(\"M-001\");",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    org.mockitoish.Spy.watch(members).save(\"M-001\");",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void ignoresACallThatATestExpectsToThrow() {
    compiler
        .addSourceLines(
            "org/junit/jupiter/api/function/Executable.java",
            "package org.junit.jupiter.api.function;",
            "public interface Executable { void execute() throws Throwable; }")
        .addSourceLines(
            "org/junit/jupiter/api/Assertions.java",
            "package org.junit.jupiter.api;",
            "import org.junit.jupiter.api.function.Executable;",
            "public class Assertions {",
            "  public static <T extends Throwable> T assertThrows(",
            "      Class<T> expected, Executable executable) { return null; }",
            "}")
        .addSourceLines(
            "org/junit/Assert.java",
            "package org.junit;",
            "public class Assert {",
            "  public static void fail() {}",
            "}")
        .addSourceLines(
            "org/assertj/core/api/ThrowableAssert.java",
            "package org.assertj.core.api;",
            "public class ThrowableAssert {",
            "  public interface ThrowingCallable { void call() throws Throwable; }",
            "  public static void assertThatThrownBy(ThrowingCallable callable) {}",
            "}")
        .addSourceLines(
            "Members.java",
            "import static org.junit.jupiter.api.Assertions.assertThrows;",
            "import static org.junit.Assert.fail;",
            "import io.github.af2b.result.Result;",
            "import org.assertj.core.api.ThrowableAssert;",
            "class Members {",
            "  Result<String, String> save(String member) { return Result.ok(member); }",
            "  Result<String, String> saveNobody() { return save(null); }",
            "  void check() {",
            "    assertThrows(NullPointerException.class, () -> save(null));",
            "    assertThrows(NullPointerException.class, this::saveNobody);",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    Runnable dropped = this::saveNobody;",
            "    ThrowableAssert.assertThatThrownBy(() -> save(null));",
            "    String missing = null;",
            "    assertThrows(NullPointerException.class, () -> save(missing));",
            "    try {",
            "      save(null);",
            "      fail();",
            "    } catch (NullPointerException expected) {",
            "    }",
            "    // BUG: Diagnostic contains: IgnoredResult",
            "    Runnable lost = () -> save(\"M-001\");",
            "  }",
            "}")
        .doTest();
  }
}
