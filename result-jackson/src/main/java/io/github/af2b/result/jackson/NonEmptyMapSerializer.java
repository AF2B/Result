package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.type.WritableTypeId;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import io.github.af2b.result.NonEmptyMap;
import java.io.IOException;
import java.util.Map;

// Writes the entries as a JSON object, in their order.
final class NonEmptyMapSerializer extends StdSerializer<NonEmptyMap<?, ?>> {

  private static final long serialVersionUID = 1L;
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
  public void serialize(NonEmptyMap<?, ?> map, JsonGenerator generator, SerializerProvider provider)
      throws IOException {
    provider.defaultSerializeValue(map.toMap(), generator);
  }

  // A type id asked for by @JsonTypeInfo or default typing goes around the entries, in the object.
  @Override
  public void serializeWithType(
      NonEmptyMap<?, ?> map,
      JsonGenerator generator,
      SerializerProvider provider,
      TypeSerializer types)
      throws IOException {
    WritableTypeId typeId =
        types.writeTypePrefix(generator, types.typeId(map, JsonToken.START_OBJECT));
    for (Map.Entry<?, ?> entry : map.toMap().entrySet()) {
      provider.findKeySerializer(keyType, null).serialize(entry.getKey(), generator, provider);
      DeclaredValues.write(entry.getValue(), valueType, generator, provider);
    }
    types.writeTypeSuffix(generator, typeId);
  }
}
