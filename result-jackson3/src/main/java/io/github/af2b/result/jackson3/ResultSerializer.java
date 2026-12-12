package io.github.af2b.result.jackson3;

import io.github.af2b.result.Result;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonToken;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.ser.std.StdSerializer;

// Writes {"ok": value} or {"err": error}.
final class ResultSerializer extends StdSerializer<Result<?, ?>> {

  private static final int VALUE_TYPE = 0;
  private static final int ERROR_TYPE = 1;

  private final JavaType valueType;
  private final JavaType errorType;

  ResultSerializer(JavaType type) {
    super(type);
    valueType = type.containedTypeOrUnknown(VALUE_TYPE);
    errorType = type.containedTypeOrUnknown(ERROR_TYPE);
  }

  @Override
  public void serialize(
      Result<?, ?> result, JsonGenerator generator, SerializationContext context) {
    generator.writeStartObject();
    writeField(result, generator, context);
    generator.writeEndObject();
  }

  // A type id asked for by @JsonTypeInfo or default typing goes around the field, in the object.
  @Override
  public void serializeWithType(
      Result<?, ?> result,
      JsonGenerator generator,
      SerializationContext context,
      TypeSerializer types) {
    WritableTypeId typeId =
        types.writeTypePrefix(generator, context, types.typeId(result, JsonToken.START_OBJECT));
    writeField(result, generator, context);
    types.writeTypeSuffix(generator, context, typeId);
  }

  private void writeField(
      Result<?, ?> result, JsonGenerator generator, SerializationContext context) {
    switch (result) {
      case Result.Ok<?, ?> success -> {
        generator.writeName(Fields.OK);
        DeclaredValues.write(success.value(), valueType, generator, context);
      }
      case Result.Err<?, ?> failure -> {
        generator.writeName(Fields.ERR);
        DeclaredValues.write(failure.error(), errorType, generator, context);
      }
    }
  }
}
