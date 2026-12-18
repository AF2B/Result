package io.github.af2b.result.slf4j;

// Names an error for a log event: the name of an enum constant, otherwise the simple name of its
// class. Never the content of the error.
final class ErrorTypes {

  private ErrorTypes() {}

  static String typeOf(Object error) {
    if (error instanceof Enum<?> constant) {
      return constant.name();
    }
    var simpleName = error.getClass().getSimpleName();
    return simpleName.isEmpty() ? error.getClass().getName() : simpleName;
  }
}
