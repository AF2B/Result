package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.type.WritableTypeId;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.jsontype.TypeSerializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import io.github.af2b.result.Result;
import java.io.IOException;

// Writes {"ok": value} or {"err": error}.
final class ResultSerializer extends StdSerializer<Result<?, ?>> {

  private static final long serialVersionUID = 1L;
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
  public void serialize(Result<?, ?> result, JsonGenerator generator, SerializerProvider provider)
      throws IOException {
    generator.writeStartObject();
    writeField(result, generator, provider);
    generator.writeEndObject();
  }

  // A type id asked for by @JsonTypeInfo or default typing goes around the field, in the object.
  @Override
  public void serializeWithType(
      Result<?, ?> result,
      JsonGenerator generator,
      SerializerProvider provider,
      TypeSerializer types)
      throws IOException {
    WritableTypeId typeId =
        types.writeTypePrefix(generator, types.typeId(result, JsonToken.START_OBJECT));
    writeField(result, generator, provider);
    types.writeTypeSuffix(generator, typeId);
  }

  private void writeField(Result<?, ?> result, JsonGenerator generator, SerializerProvider provider)
      throws IOException {
    switch (result) {
      case Result.Ok<?, ?> success -> {
        generator.writeFieldName(Fields.OK);
        DeclaredValues.write(success.value(), valueType, generator, provider);
      }
      case Result.Err<?, ?> failure -> {
        generator.writeFieldName(Fields.ERR);
        DeclaredValues.write(failure.error(), errorType, generator, provider);
      }
    }
  }
}
