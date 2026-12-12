/**
 * Kotlin extensions for {@link io.github.af2b.result.Result}. Kotlin code requires the Kotlin
 * standard library anyway; this module brings it along.
 *
 * @since 7
 */
module io.github.af2b.result.kotlin {
  requires transitive io.github.af2b.result;
  requires transitive kotlin.stdlib;
  requires static kotlinx.coroutines.core;

  exports io.github.af2b.result.kotlin;
}
