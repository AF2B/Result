package io.github.af2b.result.jqwik.snippets;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import io.github.af2b.result.jqwik.ResultArbitraries;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class JqwikSnippetsTest {

  // @start region="provide"
  @Provide
  Arbitrary<Result<Integer, String>> parsed() {
    return ResultArbitraries.results(Arbitraries.integers(), Arbitraries.strings().ofMinLength(1));
  }

  // @end

  @Property
  void errorsAreNeverEmpty(@ForAll("parsed") Result<Integer, String> result) {
    result.ifErr(error -> assertTrue(!error.isEmpty()));
  }
}
