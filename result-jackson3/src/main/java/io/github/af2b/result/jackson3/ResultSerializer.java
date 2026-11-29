package io.github.af2b.result.jackson3;

import io.github.af2b.result.Result;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ser.std.StdSerializer;

// Writes {"ok": value} or {"err": error}.
final class ResultSerializer extends StdSerializer<Result<?, ?>> {

  ResultSerializer(JavaType type) {
    super(type);
  }

  @Override
  public void serialize(
      Result<?, ?> result, JsonGenerator generator, SerializationContext context) {
    generator.writeStartObject();
    switch (result) {
      case Result.Ok<?, ?> success -> {
        generator.writeName(Fields.OK);
        context.writeValue(generator, success.value());
      }
      case Result.Err<?, ?> failure -> {
        generator.writeName(Fields.ERR);
        context.writeValue(generator, failure.error());
      }
    }
    generator.writeEndObject();
  }
}
