package io.github.af2b.result.errorprone;

import com.google.errorprone.BugCheckerRefactoringTestHelper;
import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

class NestedResultTest {

  private final CompilationTestHelper compiler =
      CompilationTestHelper.newInstance(NestedResult.class, getClass());

  @Test
  void reportsMapThatNests() {
    compiler
        .addSourceLines(
            "Ages.java",
            "import io.github.af2b.result.Result;",
            "import java.util.Optional;",
            "class Ages {",
            "  static Result<Integer, String> parse(String text) { return Result.ok(1); }",
            "  static Result<Integer, Integer> code(String text) { return Result.ok(1); }",
            "  Object nested(Result<String, String> text) {",
            "    // BUG: Diagnostic contains: flatMap",
            "    return text.map(Ages::parse);",
            "  }",
            "  Object otherError(Result<String, String> text) {",
            "    // BUG: Diagnostic contains: flatMap",
            "    return text.map(Ages::code);",
            "  }",
            "  Object flat(Result<String, String> text) { return text.flatMap(Ages::parse); }",
            "  Object plain(Result<String, String> text) { return text.map(String::length); }",
            "  Object optional(Optional<String> text) { return text.map(Ages::parse); }",
            "}")
        .doTest();
  }

  @Test
  void reportsTheMapOfAStageThatNests() {
    compiler
        .addSourceLines(
            "Ages.java",
            "import io.github.af2b.result.Result;",
            "import io.github.af2b.result.ResultStages;",
            "import java.util.concurrent.CompletionStage;",
            "class Ages {",
            "  static Result<Integer, String> parse(String text) { return Result.ok(1); }",
            "  Object nested(CompletionStage<Result<String, String>> text) {",
            "    // BUG: Diagnostic contains: flatMap",
            "    return ResultStages.map(text, Ages::parse);",
            "  }",
            "  Object flat(CompletionStage<Result<String, String>> text) {",
            "    return ResultStages.flatMap(text, Ages::parse);",
            "  }",
            "  Object plain(CompletionStage<Result<String, String>> text) {",
            "    return ResultStages.map(text, String::length);",
            "  }",
            "  Object stage(CompletionStage<String> text) { return text.thenApply(Ages::parse); }",
            "  @SuppressWarnings(\"unchecked\")",
            "  Object raw(CompletionStage text) { return ResultStages.map(text, Ages::parse); }",
            "}")
        .doTest();
    BugCheckerRefactoringTestHelper.newInstance(NestedResult.class, getClass())
        .addInputLines(
            "Ages.java",
            "import io.github.af2b.result.Result;",
            "import io.github.af2b.result.ResultStages;",
            "import java.util.concurrent.CompletionStage;",
            "class Ages {",
            "  static Result<Integer, String> parse(String text) { return Result.ok(1); }",
            "  Object nested(CompletionStage<Result<String, String>> text) {",
            "    return ResultStages.map(text, Ages::parse);",
            "  }",
            "}")
        .addOutputLines(
            "Ages.java",
            "import io.github.af2b.result.Result;",
            "import io.github.af2b.result.ResultStages;",
            "import java.util.concurrent.CompletionStage;",
            "class Ages {",
            "  static Result<Integer, String> parse(String text) { return Result.ok(1); }",
            "  Object nested(CompletionStage<Result<String, String>> text) {",
            "    return ResultStages.flatMap(text, Ages::parse);",
            "  }",
            "}")
        .doTest();
  }

  @Test
  void fixesWithFlatMapWhenTheErrorsMatch() {
    BugCheckerRefactoringTestHelper.newInstance(NestedResult.class, getClass())
        .addInputLines(
            "Ages.java",
            "import io.github.af2b.result.Result;",
            "class Ages {",
            "  static Result<Integer, String> parse(String text) { return Result.ok(1); }",
            "  static Result<Integer, Integer> code(String text) { return Result.ok(1); }",
            "  Object nested(Result<String, String> text) { return text.map(Ages::parse); }",
            "  Object other(Result<String, String> text) { return text.map(Ages::code); }",
            "}")
        .addOutputLines(
            "Ages.java",
            "import io.github.af2b.result.Result;",
            "class Ages {",
            "  static Result<Integer, String> parse(String text) { return Result.ok(1); }",
            "  static Result<Integer, Integer> code(String text) { return Result.ok(1); }",
            "  Object nested(Result<String, String> text) { return text.flatMap(Ages::parse); }",
            "  Object other(Result<String, String> text) { return text.map(Ages::code); }",
            "}")
        .doTest();
  }
}
