package io.github.af2b.result.errorprone;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

class ResultOfVoidTest {

  private final CompilationTestHelper compiler =
      CompilationTestHelper.newInstance(ResultOfVoid.class, getClass());

  @Test
  void reportsVoidValues() {
    compiler
        .addSourceLines(
            "Store.java",
            "import io.github.af2b.result.Result;",
            "import io.github.af2b.result.Unit;",
            "import java.util.List;",
            "class Store {",
            "  // BUG: Diagnostic contains: Unit",
            "  Result<Void, String> save() { return Result.err(\"down\"); }",
            "  Result<Unit, String> saved() { return Result.ok(Unit.INSTANCE); }",
            "  Result<String, Void> named() { return Result.ok(\"a\"); }",
            "  List<Void> nothing() { return List.of(); }",
            "  Result rawResult() { return Result.ok(1); }",
            "}")
        .doTest();
  }

  @Test
  void fixesWithUnit() {
    BugCheckerRefactoringTestHelper.newInstance(ResultOfVoid.class, getClass())
        .addInputLines(
            "Store.java",
            "import io.github.af2b.result.Result;",
            "class Store {",
            "  Result<Void, String> save() { return Result.err(\"down\"); }",
            "}")
        .addOutputLines(
            "Store.java",
            "import io.github.af2b.result.Result;",
            "import io.github.af2b.result.Unit;",
            "class Store {",
            "  Result<Unit, String> save() { return Result.err(\"down\"); }",
            "}")
        .doTest();
  }
}
