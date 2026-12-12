package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fasterxml.jackson.databind.util.AccessPattern;
import io.github.af2b.result.NonEmptyMap;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

// Reads a JSON object with at least one field, no value null, in its order.
final class NonEmptyMapDeserializer extends StdDeserializer<NonEmptyMap<?, ?>> {

  private static final long serialVersionUID = 1L;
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
  public NonEmptyMap<?, ?> deserialize(JsonParser parser, DeserializationContext context)
      throws IOException {
    // A type id read as a property of the object leaves the parser on the next field, or at the
    // end.
    if (!parser.isExpectedStartObjectToken()
        && !parser.hasToken(JsonToken.FIELD_NAME)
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
  public NonEmptyMap<?, ?> getNullValue(DeserializationContext context)
      throws JsonMappingException {
    return context.reportInputMismatch(this, "A NonEmptyMap is never null");
  }

  // Asked again for every null, so that each one is rejected where it is read.
  @Override
  public AccessPattern getNullAccessPattern() {
    return AccessPattern.DYNAMIC;
  }
}
