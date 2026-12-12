package io.github.af2b.result.jackson3;

import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.Version;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.deser.Deserializers;
import tools.jackson.databind.ser.Serializers;

/**
 * Teaches Jackson 3 to read and write {@link Result}. A success is written as {@code {"ok": value}}
 * and a failure as {@code {"err": error}}, as the Jackson 2 module does:
 *
 * {@snippet class=io.github.af2b.result.jackson3.snippets.Jackson3SnippetsTest region=register}
 *
 * <p>Reading needs the full type, such as a {@code TypeReference<Result<Integer, String>>} or a
 * field declared as {@code Result<Integer, String>}. JSON that is not exactly one of those two
 * shapes, or that holds {@code null}, is rejected.
 *
 * <p>Since version 8, the module also reads a {@link NonEmptySet} from a JSON array and reads and
 * writes a {@link NonEmptyMap} as a JSON object, both in their order. An empty array or object, or
 * one that holds {@code null}, is rejected. A {@code NonEmptyList} keeps the shape Jackson gives
 * its record, {@code {"head": first, "tail": [rest]}}.
 *
 * @since 3
 */
public final class ResultModule extends JacksonModule {

  private static final String NAME = "ResultModule";

  /** Builds the module. */
  public ResultModule() {
    // Registered through setupModule; nothing to prepare.
  }

  @Override
  public String getModuleName() {
    return NAME;
  }

  @Override
  public Version version() {
    // A hard-coded number would go stale at the next release.
    return Version.unknownVersion();
  }

  @Override
  public void setupModule(SetupContext context) {
    context.addSerializers(new ResultSerializers());
    context.addDeserializers(new ResultDeserializers());
  }

  private static final class ResultSerializers extends Serializers.Base {
    @Override
    public @Nullable ValueSerializer<?> findSerializer(
        SerializationConfig config,
        JavaType type,
        BeanDescription.Supplier description,
        com.fasterxml.jackson.annotation.JsonFormat.Value format) {
      if (Result.class.isAssignableFrom(type.getRawClass())) {
        return new ResultSerializer(type);
      }
      return type.hasRawClass(NonEmptyMap.class) ? new NonEmptyMapSerializer(type) : null;
    }
  }

  // Package-private for the test: Jackson itself asks hasDeserializerFor only of JDK types.
  static final class ResultDeserializers extends Deserializers.Base {
    @Override
    public @Nullable ValueDeserializer<?> findBeanDeserializer(
        JavaType type, DeserializationConfig config, BeanDescription.Supplier description) {
      // Ok and Err are named by the type ids of @JsonTypeInfo and default typing.
      if (Result.class.isAssignableFrom(type.getRawClass())) {
        return new ResultDeserializer(type);
      }
      if (type.hasRawClass(NonEmptySet.class)) {
        return new NonEmptySetDeserializer(type, config.getTypeFactory());
      }
      return type.hasRawClass(NonEmptyMap.class)
          ? new NonEmptyMapDeserializer(type, config.getTypeFactory())
          : null;
    }

    @Override
    public boolean hasDeserializerFor(DeserializationConfig config, Class<?> valueType) {
      return Result.class.isAssignableFrom(valueType)
          || valueType == NonEmptySet.class
          || valueType == NonEmptyMap.class;
    }
  }
}
