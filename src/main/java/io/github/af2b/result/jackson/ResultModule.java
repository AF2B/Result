package io.github.af2b.result.jackson;

import com.fasterxml.jackson.core.Version;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.deser.Deserializers;
import com.fasterxml.jackson.databind.ser.Serializers;
import io.github.af2b.result.Result;
import org.jspecify.annotations.Nullable;

/**
 * Teaches Jackson to read and write {@link Result}. A success is written as {@code {"ok": value}}
 * and a failure as {@code {"err": error}}:
 *
 * <pre>{@code
 * ObjectMapper mapper = new ObjectMapper().registerModule(new ResultModule());
 * }</pre>
 *
 * <p>Reading needs the full type, such as a {@code TypeReference<Result<Integer, String>>} or a
 * field declared as {@code Result<Integer, String>}. JSON that is not exactly one of those two
 * shapes, or that holds {@code null}, is rejected.
 */
// Jackson is optional at run time, so its module is not re-exported.
@SuppressWarnings("exports")
public final class ResultModule extends Module {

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
    public @Nullable JsonSerializer<?> findSerializer(
        SerializationConfig config, JavaType type, BeanDescription description) {
      return Result.class.isAssignableFrom(type.getRawClass()) ? new ResultSerializer(type) : null;
    }
  }

  private static final class ResultDeserializers extends Deserializers.Base {
    @Override
    public @Nullable JsonDeserializer<?> findBeanDeserializer(
        JavaType type, DeserializationConfig config, BeanDescription description) {
      return type.hasRawClass(Result.class) ? new ResultDeserializer(type) : null;
    }
  }
}
