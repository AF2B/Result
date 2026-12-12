package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fasterxml.jackson.databind.util.AccessPattern;
import io.github.af2b.result.NonEmptySet;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

// Reads a JSON array with at least one element, none null, in its order.
final class NonEmptySetDeserializer extends StdDeserializer<NonEmptySet<?>> {

  private static final long serialVersionUID = 1L;
  private static final int ELEMENT_TYPE = 0;

  private final JavaType elementsType;

  NonEmptySetDeserializer(JavaType type, TypeFactory types) {
    super(type);
    elementsType =
        types.constructCollectionType(
            LinkedHashSet.class, type.containedTypeOrUnknown(ELEMENT_TYPE));
  }

  @Override
  public NonEmptySet<?> deserialize(JsonParser parser, DeserializationContext context)
      throws IOException {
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
  public NonEmptySet<?> getNullValue(DeserializationContext context) throws JsonMappingException {
    return context.reportInputMismatch(this, "A NonEmptySet is never null");
  }

  // Asked again for every null, so that each one is rejected where it is read.
  @Override
  public AccessPattern getNullAccessPattern() {
    return AccessPattern.DYNAMIC;
  }
}
