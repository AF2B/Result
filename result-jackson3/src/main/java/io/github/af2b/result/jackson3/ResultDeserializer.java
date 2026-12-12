package io.github.af2b.result.jackson3;

import io.github.af2b.result.Result;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.util.AccessPattern;

// Reads exactly {"ok": value} or {"err": error}, with the types declared for the result. A type
// id naming Ok or Err, as @JsonTypeInfo or default typing write, admits only the field of that
// case.
final class ResultDeserializer extends StdDeserializer<Result<?, ?>> {

  private static final int VALUE_TYPE = 0;
  private static final int ERROR_TYPE = 1;

  private final JavaType valueType;
  private final JavaType errorType;
  private final @Nullable String onlyField;

  ResultDeserializer(JavaType type) {
    super(type);
    valueType = type.containedTypeOrUnknown(VALUE_TYPE);
    errorType = type.containedTypeOrUnknown(ERROR_TYPE);
    onlyField = onlyFieldOf(type);
  }

  @Override
  public Result<?, ?> deserialize(JsonParser parser, DeserializationContext context) {
    if (!parser.isExpectedStartObjectToken()
        && !parser.hasToken(JsonToken.PROPERTY_NAME)
        && !parser.hasToken(JsonToken.END_OBJECT)) {
      return context.reportInputMismatch(this, "A result must be a JSON object");
    }
    String field = firstField(parser);
    if (field == null) {
      return context.reportInputMismatch(this, "A result needs an \"ok\" or an \"err\" field");
    }
    if (onlyField != null && !onlyField.equals(field)) {
      return context.reportInputMismatch(
          this, "The type id of this result admits only the \"%s\" field", onlyField);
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
  public Result<?, ?> getNullValue(DeserializationContext context) {
    return context.reportInputMismatch(this, "A result is never null");
  }

  // Asked again for every null, so that each one is rejected where it is read.
  @Override
  public AccessPattern getNullAccessPattern() {
    return AccessPattern.DYNAMIC;
  }

  private static @Nullable String onlyFieldOf(JavaType type) {
    if (type.hasRawClass(Result.Ok.class)) {
      return Fields.OK;
    }
    return type.hasRawClass(Result.Err.class) ? Fields.ERR : null;
  }

  // A type id read as a property of the object leaves the parser on the next field, or at the end.
  private static @Nullable String firstField(JsonParser parser) {
    if (parser.hasToken(JsonToken.PROPERTY_NAME)) {
      return parser.currentName();
    }
    return parser.hasToken(JsonToken.END_OBJECT) ? null : parser.nextName();
  }

  private Object present(DeserializationContext context, @Nullable Object content) {
    if (content == null) {
      return context.reportInputMismatch(this, "A result never holds null");
    }
    return content;
  }
}
