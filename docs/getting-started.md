# Getting started

`Result<T, E>` is a value that holds either a success of type `T` or an error of type `E`. A method that can fail says so in its return type, and the compiler checks that callers handle both cases.

This page reads lines of a file that enroll members in a health plan. The first line is fine, the second names a plan that does not exist and the third cannot be read.

## Install

The library needs Java 21 or newer and has no dependencies. With Maven:

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result</artifactId>
  <version>8</version>
</dependency>
```

With Gradle:

```kotlin
implementation("io.github.af2b:result:8")
```

If your project uses Java modules, add `requires io.github.af2b.result;` to `module-info.java`.

With more than one module, import `result-bom` to keep them at the same version: see [Modules](modules.md#align-the-versions).

The guides follow the main branch. What the [changelog](https://github.com/AF2B/Result/blob/main/CHANGELOG.md) lists under *Unreleased* arrives in the next version; the latest published version is 8.

## Name what can go wrong

Write one sealed interface for the errors, with a record for each way to fail. Each record carries what the caller needs to react:

```java
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Set;

record Member(String id, String plan) {}

sealed interface EnrollError {}
record Unreadable(String line) implements EnrollError {}
record UnknownPlan(String plan) implements EnrollError {}
```

## Return a result

`Result.ok` holds a success and `Result.err` an error. `filter` turns a success into an error when a check fails:

```java
static final Set<String> PLANS = Set.of("BASIC", "PREMIUM");

static Result<Member, EnrollError> enroll(String line) {
  String[] fields = line.split(";");
  if (fields.length != 2) {
    return Result.err(new Unreadable(line));
  }
  return Result.<Member, EnrollError>ok(new Member(fields[0], fields[1]))
      .filter(
          member -> PLANS.contains(member.plan()),
          member -> new UnknownPlan(member.plan()));
}
```

## Handle every case

`Result` is sealed too, so a `switch` reads the success and each error in one place. It has no `default`:

```java
static String report(Result<Member, EnrollError> result) {
  return switch (result) {
    case Result.Ok(var member) -> member.id() + " joins " + member.plan();
    case Result.Err(UnknownPlan(var plan)) -> "there is no plan " + plan;
    case Result.Err(Unreadable(var line)) -> "cannot read: " + line;
  };
}
```

## Run it

```java
public static void main(String[] args) {
  for (String line : List.of("M-001;BASIC", "M-002;GOLD", "M-003")) {
    System.out.println(report(enroll(line)));
  }
}
```

```text output
M-001 joins BASIC
there is no plan GOLD
cannot read: M-003
```

## Add a case and let the compiler find the callers

Suppose a contract can be closed to new members. Add the error:

```java ignore
record ContractClosed(String closedOn) implements EnrollError {}
```

`report` no longer compiles, because its `switch` does not say what to do with a closed contract:

```text
error: the switch expression does not cover all possible input values
  return switch (result) {
         ^
```

Every `switch` over `EnrollError` fails the same way until it handles the new case. An unchecked exception would have compiled and reached production.

## Where to go next

- [Reading a result](reading-results.md): the ways to get the value out, and when to use each.
- [Chaining steps](chaining-steps.md): run the next step only when the one before it succeeded.
- [Keeping every error](keeping-every-error.md): validate a form or a file and report all the problems at once.
- [Spring Boot](spring-boot.md): return a `Result` from a controller.
