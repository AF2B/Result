package io.github.af2b.result.jackson3;

import io.github.af2b.result.NonEmptyMap;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ser.std.StdSerializer;

// Writes the entries as a JSON object, in their order.
final class NonEmptyMapSerializer extends StdSerializer<NonEmptyMap<?, ?>> {

  NonEmptyMapSerializer(JavaType type) {
    super(type);
  }

  @Override
  public void serialize(
      NonEmptyMap<?, ?> map, JsonGenerator generator, SerializationContext context) {
    context.writeValue(generator, map.toMap());
  }
}
