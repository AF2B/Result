# Logging

`result-slf4j` logs the errors of results as structured SLF4J events. An event names the type of the error and leaves its content out, unless a function says what may be read.

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-slf4j</artifactId>
  <version>9</version>
</dependency>
```

## Why the content stays out

An error often holds what a person typed or what a record says about them: a document number, a name, a plan, a diagnosis. A record prints every field in its `toString`, so `log.warn("not closed: {}", error)` writes all of that to the logs, where it is kept, copied and read by more people than the data itself. Under data protection laws such as the LGPD and the GDPR, health data is sensitive data.

`ResultLog` writes the message and the type of the error, which is enough to count, alert and search:

```java
import io.github.af2b.result.slf4j.ResultLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

sealed interface CloseError {}
record InvalidDocument(String document) implements CloseError {}
record Late(String period) implements CloseError {}

static final Logger LOGGER = LoggerFactory.getLogger("billing");
static final ResultLog<CloseError> CLOSINGS = ResultLog.of(LOGGER, "invoice not closed");

static Result<String, CloseError> close(Result<String, CloseError> closing) {
  return CLOSINGS.log(closing);
}
```

An error `InvalidDocument("000.000.000-00")` gives one event at `WARN`:

| Part | Value |
|---|---|
| message | `invoice not closed` |
| `error.type` | `InvalidDocument` |

The type is the name of an enum constant, otherwise the simple name of the class of the error. An error wrapped by `context` is named by the error it wraps. `namingErrors` takes another function, such as one that gives the code of a closed set of errors. A success logs nothing.

## Add what may be read

`withDetail` adds the key `error.detail`, with the text that a function gives. The function decides what is safe to read: a period, a plan, an identifier with its digits masked.

```java
static final ResultLog<CloseError> DETAILED =
    ResultLog.<CloseError>of(LOGGER, "invoice not closed")
        .withDetail(
            error ->
                switch (error) {
                  case InvalidDocument invalid -> "document of length " + invalid.document().length();
                  case Late late -> "period " + late.period();
                });
```

A switch over a sealed interface makes the compiler ask for a detail when a new error appears.

## Levels and cost

Events go at `WARN` by default. `atLevel(Level.INFO)` suits errors that are part of the normal flow, such as a line rejected by validation. When the level is disabled, neither the name nor the detail function runs.

A log is immutable: `atLevel`, `namingErrors` and `withDetail` return a new one, so a constant can serve a whole class.

## Where the keys go

The keys travel as SLF4J key values, not inside the message. Logback prints them with `%kvp` in a pattern, and its JSON encoders write them as fields; see the manual of your backend for others. A backend that does not take key values gets them before the message, as `error.type=InvalidDocument invoice not closed`.
