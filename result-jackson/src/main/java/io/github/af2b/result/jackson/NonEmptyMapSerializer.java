package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import io.github.af2b.result.NonEmptyMap;
import java.io.IOException;

// Writes the entries as a JSON object, in their order.
final class NonEmptyMapSerializer extends StdSerializer<NonEmptyMap<?, ?>> {

  private static final long serialVersionUID = 1L;

  NonEmptyMapSerializer(JavaType type) {
    super(type);
  }

  @Override
  public void serialize(NonEmptyMap<?, ?> map, JsonGenerator generator, SerializerProvider provider)
      throws IOException {
    provider.defaultSerializeValue(map.toMap(), generator);
  }
}
