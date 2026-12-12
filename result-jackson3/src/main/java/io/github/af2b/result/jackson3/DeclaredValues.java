package io.github.af2b.result.jackson3;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.jsontype.TypeSerializer;

// Writes a content as Jackson writes a property: with the type id its declared type asks for, as
// default typing does for Object, so that the reader, which knows only that type, finds the id.
final class DeclaredValues {

  private DeclaredValues() {}

  static void write(
      Object content, JavaType declared, JsonGenerator generator, SerializationContext context) {
    TypeSerializer types = context.findTypeSerializer(declared);
    if (types == null) {
      context.writeValue(generator, content);
      return;
    }
    context
        .findValueSerializer(content.getClass())
        .serializeWithType(content, generator, context, types);
  }
}
