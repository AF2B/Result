package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.util.AccessPattern;
import io.github.af2b.result.Result;
import java.io.IOException;
import org.jspecify.annotations.Nullable;

// Reads exactly {"ok": value} or {"err": error}, with the types declared for the result.
final class ResultDeserializer extends StdDeserializer<Result<?, ?>> {

  private static final long serialVersionUID = 1L;
  private static final int VALUE_TYPE = 0;
  private static final int ERROR_TYPE = 1;

  private final JavaType valueType;
  private final JavaType errorType;

  ResultDeserializer(JavaType type) {
    super(type);
    valueType = type.containedTypeOrUnknown(VALUE_TYPE);
    errorType = type.containedTypeOrUnknown(ERROR_TYPE);
  }

  @Override
  public Result<?, ?> deserialize(JsonParser parser, DeserializationContext context)
      throws IOException {
    if (!parser.isExpectedStartObjectToken()) {
      return context.reportInputMismatch(this, "A result must be a JSON object");
    }
    String field = parser.nextFieldName();
    if (field == null) {
      return context.reportInputMismatch(this, "A result needs an \"ok\" or an \"err\" field");
    }
    parser.nextToken();
    Result<?, ?> result =
        switch (field) {
          case Fields.OK -> Result.ok(present(context, context.readValue(parser, valueType)));
          case Fields.ERR -> Result.err(present(context, context.readValue(parser, errorType)));
          default -> context.reportInputMismatch(this, "Unknown field \"%s\" in a result", field);
        };
    if (parser.nextToken() != JsonToken.END_OBJECT) {
      return context.reportInputMismatch(this, "A result holds exactly one field");
    }
    return result;
  }

  // A JSON null never reaches deserialize: Jackson asks for this value instead.
  @Override
  public Result<?, ?> getNullValue(DeserializationContext context) throws JsonMappingException {
    return context.reportInputMismatch(this, "A result is never null");
  }

  // Asked again for every null, so that each one is rejected where it is read.
  @Override
  public AccessPattern getNullAccessPattern() {
    return AccessPattern.DYNAMIC;
  }

  private Object present(DeserializationContext context, @Nullable Object content)
      throws IOException {
    if (content == null) {
      return context.reportInputMismatch(this, "A result never holds null");
    }
    return content;
  }
}
