package io.github.af2b.result.jackson3;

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
 * <pre>{@code
 * JsonMapper mapper = JsonMapper.builder().addModule(new ResultModule()).build();
 * }</pre>
 *
 * <p>Reading needs the full type, such as a {@code TypeReference<Result<Integer, String>>} or a
 * field declared as {@code Result<Integer, String>}. JSON that is not exactly one of those two
 * shapes, or that holds {@code null}, is rejected.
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
      return Result.class.isAssignableFrom(type.getRawClass()) ? new ResultSerializer(type) : null;
    }
  }

  // Package-private for the test: Jackson itself asks hasDeserializerFor only of JDK types.
  static final class ResultDeserializers extends Deserializers.Base {
    @Override
    public @Nullable ValueDeserializer<?> findBeanDeserializer(
        JavaType type, DeserializationConfig config, BeanDescription.Supplier description) {
      return type.hasRawClass(Result.class) ? new ResultDeserializer(type) : null;
    }

    @Override
    public boolean hasDeserializerFor(DeserializationConfig config, Class<?> valueType) {
      return valueType == Result.class;
    }
  }
}
