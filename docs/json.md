# JSON

A success is written as `{"ok": value}` and an error as `{"err": error}`. Add the module of the Jackson version you use:

| Jackson | Artifact |
|---|---|
| 2 | `result-jackson` |
| 3 | `result-jackson3` |

## Jackson 3

Register `ResultModule` in the mapper. Reading needs the full type, as in the `TypeReference`:

```java
import io.github.af2b.result.Result;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

record Member(String id, String plan) {}
record Lookup(String id, Result<Member, String> member) {}

static final JsonMapper JSON =
    JsonMapper.builder()
        .addModule(new io.github.af2b.result.jackson3.ResultModule())
        .build();

public static void main(String[] args) {
  var found = new Lookup("M-001", Result.ok(new Member("M-001", "BASIC")));
  var missing = new Lookup("M-999", Result.err("not found"));
  System.out.println(JSON.writeValueAsString(found));
  System.out.println(JSON.writeValueAsString(missing));

  Result<Member, String> read =
      JSON.readValue(
          "{\"err\": \"not found\"}",
          new TypeReference<Result<Member, String>>() {});
  System.out.println(read);
}
```

```text output
{"id":"M-001","member":{"ok":{"id":"M-001","plan":"BASIC"}}}
{"id":"M-999","member":{"err":"not found"}}
Err[error=not found]
```

With Spring Boot, `result-spring-boot` registers the module for you.

## Jackson 2

```java
static final ObjectMapper MAPPER =
    new ObjectMapper().registerModule(new ResultModule());
```

A success without a value, `Result<Unit, E>`, is `{"ok":"INSTANCE"}`: a client in another language reads the `ok` member and ignores its value.

## What is rejected

Reading fails for any other shape, for a `null` inside a result, and for a JSON `null` or a missing field where a result is expected. A result is never `null`.

## Non-empty collections

| Type | JSON |
|---|---|
| `NonEmptySet` | an array |
| `NonEmptyMap` | an object |
| `NonEmptyList` | the shape of its record, `{"head": first, "tail": [rest]}` |

An empty array or object, or one that holds `null`, is rejected for a set or a map. Send `toList()` of a `NonEmptyList` when the client expects an array.

Both modules run in a GraalVM native image with no configuration of yours: they ship the reflection metadata that Jackson needs to write and build a `NonEmptyList`, an `ErrorContext` and a `Partition`.
