package io.github.af2b.result.fuzz;

import io.github.af2b.result.Result;

// What both fuzz targets require of a result that was read.
final class RoundTrip {

  private RoundTrip() {}

  // Fails unless the result reads back as itself once written.
  static void require(Result<?, ?> read, Result<?, ?> readBack) {
    if (!read.equals(readBack)) {
      throw new IllegalStateException("read " + read + " but read back " + readBack);
    }
  }
}
