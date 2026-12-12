package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import java.io.IOException;

// Writes a content as Jackson writes a property: with the type id its declared type asks for, as
// default typing does for Object, so that the reader, which knows only that type, finds the id.
final class DeclaredValues {

  private DeclaredValues() {}

  static void write(
      Object content, JavaType declared, JsonGenerator generator, SerializerProvider provider)
      throws IOException {
    TypeSerializer types = provider.findTypeSerializer(declared);
    if (types == null) {
      provider.defaultSerializeValue(content, generator);
      return;
    }
    provider
        .findValueSerializer(content.getClass(), null)
        .serializeWithType(content, generator, provider, types);
  }
}
