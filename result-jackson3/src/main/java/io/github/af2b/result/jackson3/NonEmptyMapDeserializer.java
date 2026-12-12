package io.github.af2b.result.jackson3;

import io.github.af2b.result.NonEmptyMap;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.util.AccessPattern;

// Reads a JSON object with at least one field, no value null, in its order.
final class NonEmptyMapDeserializer extends StdDeserializer<NonEmptyMap<?, ?>> {

  private static final int KEY_TYPE = 0;
  private static final int VALUE_TYPE = 1;

  private final JavaType entriesType;

  NonEmptyMapDeserializer(JavaType type, TypeFactory types) {
    super(type);
    entriesType =
        types.constructMapType(
            LinkedHashMap.class,
            type.containedTypeOrUnknown(KEY_TYPE),
            type.containedTypeOrUnknown(VALUE_TYPE));
  }

  @Override
  public NonEmptyMap<?, ?> deserialize(JsonParser parser, DeserializationContext context) {
    // A type id read as a property of the object leaves the parser on the next field, or at the
    // end.
    if (!parser.isExpectedStartObjectToken()
        && !parser.hasToken(JsonToken.PROPERTY_NAME)
        && !parser.hasToken(JsonToken.END_OBJECT)) {
      return context.reportInputMismatch(this, "A NonEmptyMap must be a JSON object");
    }
    Map<?, ?> entries = context.readValue(parser, entriesType);
    if (entries.containsKey(null) || entries.containsValue(null)) {
      return context.reportInputMismatch(this, "A NonEmptyMap never holds null");
    }
    var map = NonEmptyMap.from(entries);
    if (map.isEmpty()) {
      return context.reportInputMismatch(this, "A NonEmptyMap needs an entry");
    }
    return map.orElseThrow();
  }

  // A JSON null never reaches deserialize: Jackson asks for this value instead.
  @Override
  public NonEmptyMap<?, ?> getNullValue(DeserializationContext context) {
    return context.reportInputMismatch(this, "A NonEmptyMap is never null");
  }

  // Asked again for every null, so that each one is rejected where it is read.
  @Override
  public AccessPattern getNullAccessPattern() {
    return AccessPattern.DYNAMIC;
  }
}
