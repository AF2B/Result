package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import io.github.af2b.result.Result;
import java.io.IOException;

// Writes {"ok": value} or {"err": error}.
final class ResultSerializer extends StdSerializer<Result<?, ?>> {

  private static final long serialVersionUID = 1L;

  ResultSerializer(JavaType type) {
    super(type);
  }

  @Override
  public void serialize(Result<?, ?> result, JsonGenerator generator, SerializerProvider provider)
      throws IOException {
    generator.writeStartObject();
    switch (result) {
      case Result.Ok<?, ?> success -> {
        generator.writeFieldName(Fields.OK);
        provider.defaultSerializeValue(success.value(), generator);
      }
      case Result.Err<?, ?> failure -> {
        generator.writeFieldName(Fields.ERR);
        provider.defaultSerializeValue(failure.error(), generator);
      }
    }
    generator.writeEndObject();
  }
}
