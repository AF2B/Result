package io.github.af2b.result.javalin;

import io.javalin.http.HttpStatus;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The body of an RFC 9457 problem detail, written as JSON by the JSON mapper of Javalin.
 *
 * @param type identifies the kind of problem; {@code about:blank} when the status says it all
 * @param title the summary of the kind of problem, such as the reason phrase of the status
 * @param status the HTTP status of the error, from 400 to 599: a client or a server error
 * @param detail the explanation of this occurrence, or {@code null} to show none
 * @param instance identifies this occurrence, such as the path of the request, or {@code null} to
 *     show none
 * @param properties the extension members, written next to the standard ones in their order, such
 *     as the fields that failed a validation
 * @since 9
 */
// The nullness annotation is optional at run time, so its module is not re-exported.
@SuppressWarnings("exports")
public record Problem(
    URI type,
    String title,
    int status,
    @Nullable String detail,
    @Nullable URI instance,
    Map<String, Object> properties) {

  /** The media type of a problem detail written as JSON. */
  public static final String MEDIA_TYPE = "application/problem+json";

  /** The type of a problem that the status describes alone. */
  public static final URI BLANK = URI.create("about:blank");

  // A problem describes an error. Any other status would answer it as information, a success or a
  // redirection, which the client would not read as an error.
  private static final int FIRST_STATUS = 400;
  private static final int LAST_STATUS = 599;
  private static final String UNKNOWN_TITLE_PREFIX = "HTTP ";
  private static final String TYPE = "type";
  private static final String TITLE = "title";
  private static final String STATUS = "status";
  private static final String DETAIL = "detail";
  private static final String INSTANCE = "instance";
  private static final Set<String> STANDARD_MEMBERS = Set.of(TYPE, TITLE, STATUS, DETAIL, INSTANCE);

  /**
   * Rejects a missing type, title or extension member, a status that is not that of an error, and
   * an extension member named as a standard one. Keeps a copy of the extension members.
   */
  public Problem(
      URI type,
      String title,
      int status,
      @Nullable String detail,
      @Nullable URI instance,
      Map<String, Object> properties) {
    this.type = Objects.requireNonNull(type, TYPE);
    this.title = Objects.requireNonNull(title, TITLE);
    if (!isError(status)) {
      throw new IllegalArgumentException("Not the HTTP status of an error: " + status);
    }
    var copy = new LinkedHashMap<String, Object>(Objects.requireNonNull(properties, "properties"));
    copy.forEach(Problem::checkExtension);
    this.status = status;
    this.detail = detail;
    this.instance = instance;
    this.properties = Collections.unmodifiableMap(copy);
  }

  /**
   * Reads the extension members, in the order they were given.
   *
   * @return the extension members, in an unmodifiable map
   */
  @Override
  public Map<String, Object> properties() {
    return Collections.unmodifiableMap(properties);
  }

  /**
   * A problem without an instance or extension members.
   *
   * @param type identifies the kind of problem
   * @param title the summary of the kind of problem
   * @param status the HTTP status, from 100 to 599
   * @param detail the explanation of this occurrence, or {@code null} to show none
   */
  public Problem(URI type, String title, int status, @Nullable String detail) {
    this(type, title, status, detail, null, Map.of());
  }

  // Whether a status is that of a client or a server error, the only ones a problem answers with.
  static boolean isError(int status) {
    return status >= FIRST_STATUS && status <= LAST_STATUS;
  }

  // Rejects a missing name or value, and the name of a standard member.
  private static void checkExtension(@Nullable String name, @Nullable Object value) {
    Objects.requireNonNull(name, "property name");
    if (STANDARD_MEMBERS.contains(name)) {
      throw new IllegalArgumentException("A standard member, not an extension: " + name);
    }
    Objects.requireNonNull(value, name);
  }

  /**
   * The same problem with another type, for a kind of problem that the status does not describe
   * alone.
   *
   * @param type identifies the kind of problem
   * @return the problem with this type
   */
  public Problem withType(URI type) {
    return new Problem(type, title, status, detail, instance, properties);
  }

  /**
   * The same problem with an instance that identifies this occurrence.
   *
   * @param instance identifies this occurrence, or {@code null} to show none
   * @return the problem with this instance
   */
  public Problem withInstance(@Nullable URI instance) {
    return new Problem(type, title, status, detail, instance, properties);
  }

  /**
   * The same problem with one more extension member, or with a new value for it.
   *
   * @param name the name of the member; not the name of a standard member
   * @param value the value of the member, which the JSON mapper of Javalin writes
   * @return the problem with this member
   */
  public Problem withProperty(String name, Object value) {
    var more = new LinkedHashMap<>(properties);
    more.put(Objects.requireNonNull(name, "property name"), value);
    return new Problem(type, title, status, detail, instance, more);
  }

  // The members of the JSON object, in order, leaving out the absent ones.
  Map<String, Object> members() {
    var members = new LinkedHashMap<String, Object>();
    members.put(TYPE, type.toString());
    members.put(TITLE, title);
    members.put(STATUS, status);
    if (detail != null) {
      members.put(DETAIL, detail);
    }
    if (instance != null) {
      members.put(INSTANCE, instance.toString());
    }
    members.putAll(properties);
    return members;
  }

  /**
   * The problem that a status describes, titled with its reason phrase.
   *
   * @param status the status
   * @param detail the explanation of this occurrence, or {@code null} to show none
   * @return the problem
   */
  public static Problem of(HttpStatus status, @Nullable String detail) {
    Objects.requireNonNull(status, "status");
    return new Problem(BLANK, status.getMessage(), status.getCode(), detail);
  }

  /**
   * The problem that a status code describes, titled with its reason phrase, or with the code alone
   * when Javalin knows no reason phrase for it.
   *
   * @param status the status code, from 100 to 599
   * @param detail the explanation of this occurrence, or {@code null} to show none
   * @return the problem
   */
  public static Problem of(int status, @Nullable String detail) {
    var known = HttpStatus.forStatus(status);
    return known == HttpStatus.UNKNOWN
        ? new Problem(BLANK, UNKNOWN_TITLE_PREFIX + status, status, detail)
        : of(known, detail);
  }
}
