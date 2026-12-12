package io.github.af2b.result.errorprone;

import java.util.List;
import java.util.Optional;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import org.jspecify.annotations.Nullable;

// Reads types through javax.lang.model, which needs no access to the javac internals.
final class ResultTypes {

  static final String RESULT = "io.github.af2b.result.Result";
  static final String UNIT = "io.github.af2b.result.Unit";
  private static final String OK = "io.github.af2b.result.Result.Ok";
  private static final String ERR = "io.github.af2b.result.Result.Err";

  private ResultTypes() {}

  /** The type as a declared type, if it is one. */
  static Optional<DeclaredType> declared(@Nullable TypeMirror type) {
    return type != null && type.getKind() == TypeKind.DECLARED
        ? Optional.of((DeclaredType) type)
        : Optional.empty();
  }

  static boolean named(@Nullable TypeMirror type, String name) {
    return declared(type)
        .map(
            declared -> ((TypeElement) declared.asElement()).getQualifiedName().contentEquals(name))
        .orElse(false);
  }

  /** Whether the type is {@code Result}, {@code Ok} or {@code Err}; false for no type. */
  static boolean isResult(@Nullable TypeMirror type) {
    return named(type, RESULT) || named(type, OK) || named(type, ERR);
  }

  /** The type arguments of a result type, value first; empty for a raw or other type. */
  static List<? extends TypeMirror> arguments(@Nullable TypeMirror type) {
    return isResult(type)
        ? declared(type).map(DeclaredType::getTypeArguments).orElse(List.of())
        : List.of();
  }
}
