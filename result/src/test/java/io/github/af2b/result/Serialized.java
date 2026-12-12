package io.github.af2b.result;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

/** Writes objects with Java serialization and reads them back. */
final class Serialized {

  private Serialized() {}

  static byte[] bytes(Object original) throws IOException {
    var bytes = new ByteArrayOutputStream();
    try (var output = new ObjectOutputStream(bytes)) {
      output.writeObject(original);
    }
    return bytes.toByteArray();
  }

  static Object read(byte[] bytes) throws IOException, ClassNotFoundException {
    try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
      return input.readObject();
    }
  }

  static Object roundTrip(Object original) throws IOException, ClassNotFoundException {
    return read(bytes(original));
  }

  /**
   * An object and a part of it in one stream, as a forged stream can carry them: reading the stream
   * hands out the part the object was read with.
   */
  record Sharing(Object whole, Object part) implements java.io.Serializable {}

  /** Opens a private field, to forge what a stream could carry. */
  static java.lang.reflect.Field field(Object owner, String name) throws NoSuchFieldException {
    var field = owner.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field;
  }
}
