package io.github.af2b.result.jackson3;

import io.github.af2b.result.NonEmptySet;
import java.util.LinkedHashSet;
import java.util.Set;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.util.AccessPattern;

// Reads a JSON array with at least one element, none null, in its order.
final class NonEmptySetDeserializer extends StdDeserializer<NonEmptySet<?>> {

  private static final int ELEMENT_TYPE = 0;

  private final JavaType elementsType;

  NonEmptySetDeserializer(JavaType type, TypeFactory types) {
    super(type);
    elementsType =
        types.constructCollectionType(
            LinkedHashSet.class, type.containedTypeOrUnknown(ELEMENT_TYPE));
  }

  @Override
  public NonEmptySet<?> deserialize(JsonParser parser, DeserializationContext context) {
    if (!parser.isExpectedStartArrayToken()) {
      return context.reportInputMismatch(this, "A NonEmptySet must be a JSON array");
    }
    Set<?> elements = context.readValue(parser, elementsType);
    if (elements.contains(null)) {
      return context.reportInputMismatch(this, "A NonEmptySet never holds null");
    }
    var set = NonEmptySet.from(elements);
    if (set.isEmpty()) {
      return context.reportInputMismatch(this, "A NonEmptySet needs an element");
    }
    return set.orElseThrow();
  }

  // A JSON null never reaches deserialize: Jackson asks for this value instead.
  @Override
  public NonEmptySet<?> getNullValue(DeserializationContext context) {
    return context.reportInputMismatch(this, "A NonEmptySet is never null");
  }

  // Asked again for every null, so that each one is rejected where it is read.
  @Override
  public AccessPattern getNullAccessPattern() {
    return AccessPattern.DYNAMIC;
  }
}
