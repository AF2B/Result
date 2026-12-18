package io.github.af2b.result.slf4j;

import io.github.af2b.result.ErrorContext;

// Names an error for a log event: the name of an enum constant, otherwise the simple name of its
// class. Never the content of the error.
final class ErrorTypes {

  private ErrorTypes() {}

  // An error wrapped by ErrorContext is named by the error it wraps: its steps vary too much for a
  // name.
  static String typeOf(Object error) {
    Object named = error;
    while (named instanceof ErrorContext<?> context) {
      named = context.error();
    }
    if (named instanceof Enum<?> constant) {
      return constant.name();
    }
    var simpleName = named.getClass().getSimpleName();
    return simpleName.isEmpty() ? named.getClass().getName() : simpleName;
  }
}
