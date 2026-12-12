package io.github.af2b.result.jackson3;

import io.github.af2b.result.NonEmptyMap;
import java.util.Map;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonToken;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.std.StdSerializer;

// Writes the entries as a JSON object, in their order.
final class NonEmptyMapSerializer extends StdSerializer<NonEmptyMap<?, ?>> {

  private static final int KEY_TYPE = 0;
  private static final int VALUE_TYPE = 1;

  private final JavaType keyType;
  private final JavaType valueType;

  NonEmptyMapSerializer(JavaType type) {
    super(type);
    keyType = type.containedTypeOrUnknown(KEY_TYPE);
    valueType = type.containedTypeOrUnknown(VALUE_TYPE);
  }

  @Override
  public void serialize(
      NonEmptyMap<?, ?> map, JsonGenerator generator, SerializationContext context) {
    context.writeValue(generator, map.toMap());
  }

  // A type id asked for by @JsonTypeInfo or default typing goes around the entries, in the object.
  @Override
  public void serializeWithType(
      NonEmptyMap<?, ?> map,
      JsonGenerator generator,
      SerializationContext context,
      TypeSerializer types) {
    WritableTypeId typeId =
        types.writeTypePrefix(generator, context, types.typeId(map, JsonToken.START_OBJECT));
    for (Map.Entry<?, ?> entry : map.toMap().entrySet()) {
      context.findKeySerializer(keyType, null).serialize(entry.getKey(), generator, context);
      DeclaredValues.write(entry.getValue(), valueType, generator, context);
    }
    types.writeTypeSuffix(generator, context, typeId);
  }
}
