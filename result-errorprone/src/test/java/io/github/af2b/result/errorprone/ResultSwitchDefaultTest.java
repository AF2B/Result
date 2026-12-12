package io.github.af2b.result.errorprone;

import com.google.errorprone.CompilationTestHelper;
import org.junit.jupiter.api.Test;

class ResultSwitchDefaultTest {

  private final CompilationTestHelper compiler =
      CompilationTestHelper.newInstance(ResultSwitchDefault.class, getClass());

  @Test
  void reportsDefaultBranches() {
    compiler
        .addSourceLines(
            "Describe.java",
            "import io.github.af2b.result.Result;",
            "class Describe {",
            "  String expression(Result<Integer, String> result) {",
            "    return switch (result) {",
            "      case Result.Ok<Integer, String>(var value) -> \"age \" + value;",
            "      // BUG: Diagnostic contains: match Ok and Err",
            "      default -> \"unknown\";",
            "    };",
            "  }",
            "  void statement(Result<Integer, String> result) {",
            "    switch (result) {",
            "      case Result.Ok<Integer, String>(var value) -> System.out.println(value);",
            "      // BUG: Diagnostic contains: match Ok and Err",
            "      default -> {}",
            "    }",
            "  }",
            "  String exhaustive(Result<Integer, String> result) {",
            "    return switch (result) {",
            "      case Result.Ok<Integer, String>(var value) -> \"age \" + value;",
            "      case Result.Err<Integer, String>(var error) -> error;",
            "    };",
            "  }",
            "  String everyResult(Result<Integer, String> result) {",
            "    return switch (result) {",
            "      case Result.Ok<Integer, String>(var value) -> \"age \" + value;",
            "      // BUG: Diagnostic contains: match Ok and Err",
            "      case Result<Integer, String> other -> \"unknown\";",
            "    };",
            "  }",
            "  String everyObject(Result<Integer, String> result) {",
            "    return switch (result) {",
            "      case Result.Err<Integer, String>(var error) -> error;",
            "      // BUG: Diagnostic contains: match Ok and Err",
            "      case Object other -> \"unknown\";",
            "    };",
            "  }",
            "  String guarded(Result<Integer, String> result) {",
            "    return switch (result) {",
            "      case Result<Integer, String> any when any.isOk() -> \"ok\";",
            "      case Result.Ok<Integer, String>(var value) -> \"age \" + value;",
            "      case Result.Err<Integer, String>(var error) -> error;",
            "    };",
            "  }",
            "  String typePatterns(Result<Integer, String> result) {",
            "    return switch (result) {",
            "      case Result.Ok<Integer, String> ok -> \"ok\";",
            "      case Result.Err<Integer, String> err -> err.error();",
            "    };",
            "  }",
            "  String other(Object value) {",
            "    return switch (value) {",
            "      case String text -> text;",
            "      default -> \"other\";",
            "    };",
            "  }",
            "}")
        .doTest();
  }
}
