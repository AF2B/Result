# Keeping every error

A person who fills in a form wants to see every mistake, not the first one. The same goes for a file with a thousand lines. When steps do not depend on each other, run them all and keep every error.

| You have | First error | Every error |
|---|---|---|
| 2 to 8 results of different types | `zip` | `zipAll`; more than 8 [by groups](#more-than-eight-fields) |
| a list, and a function that gives a result | `traverse` | `traverseAll` |
| a list of results | `sequence` | `sequenceAll` |
| a list of results, some of them bad | | `partition` keeps both sides |

`traverse`, `sequence`, `traverseAll` and `sequenceAll` also take a `Stream`; the first error stops `traverse` and `sequence` from reading the rest, while the `All` methods read every item.

The methods that end in `All` give a `NonEmptyList` of errors. An error without any error in it cannot be built, so no caller has to check for an empty list.

## A form

`zipAll` checks the fields and, when all of them are valid, calls the constructor:

```java
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Set;

record Movement(String type, String memberId, String plan) {}

sealed interface FieldError {}
record WrongFieldCount(int count) implements FieldError {}
record UnknownType(String code) implements FieldError {}
record InvalidId(String id) implements FieldError {}
record UnknownPlan(String plan) implements FieldError {}

static final Set<String> TYPES = Set.of("INCLUSION", "EXCLUSION");
static final Set<String> PLANS = Set.of("BASIC", "PREMIUM");

static Result<Movement, NonEmptyList<FieldError>> movement(
    String type, String id, String plan) {
  return Result.zipAll(
      Result.<String, FieldError>ok(type).filter(TYPES::contains, UnknownType::new),
      Result.<String, FieldError>ok(id)
          .filter(text -> text.startsWith("M-"), InvalidId::new),
      Result.<String, FieldError>ok(plan).filter(PLANS::contains, UnknownPlan::new),
      Movement::new);
}
```

## More than eight fields

`zipAll` takes up to eight results. A form with more fields usually has groups that are values of their own: the holder, the coverage, the address. Validate each group with `zipAll`, then the groups with another `zipAll`, and join their lists of errors with `flatMap`:

```java
record Holder(String name, String document) {}
record Coverage(String plan, String accommodation) {}
record Enrollment(Holder holder, Coverage coverage, String company) {}

record BlankField(String field) implements FieldError {}
record UnknownAccommodation(String code) implements FieldError {}

static final Set<String> ACCOMMODATIONS = Set.of("WARD", "PRIVATE");

static Result<String, FieldError> required(String field, String text) {
  return Result.<String, FieldError>ok(text)
      .filter(value -> !value.isBlank(), value -> new BlankField(field));
}

static Result<Holder, NonEmptyList<FieldError>> holder(String name, String document) {
  return Result.zipAll(
      required("name", name),
      required("document", document).filter(text -> text.startsWith("M-"), InvalidId::new),
      Holder::new);
}

static Result<Coverage, NonEmptyList<FieldError>> coverage(String plan, String accommodation) {
  return Result.zipAll(
      Result.<String, FieldError>ok(plan).filter(PLANS::contains, UnknownPlan::new),
      required("accommodation", accommodation)
          .filter(ACCOMMODATIONS::contains, UnknownAccommodation::new),
      Coverage::new);
}

static Result<Enrollment, NonEmptyList<FieldError>> enrollment(
    String name, String document, String plan, String accommodation, String company) {
  return Result.zipAll(
          holder(name, document),
          coverage(plan, accommodation),
          required("company", company).mapError(NonEmptyList::of),
          Enrollment::new)
      .mapError(groups -> groups.flatMap(errors -> errors));
}
```

Every group runs, so a blank name and an unknown plan come back together. Each group stays small enough to read and to test on its own.

## A file

`traverseAll` does the same for a list. Each rejected line keeps its own errors:

```java
record RejectedLine(String line, NonEmptyList<FieldError> errors) {}

static Result<Movement, RejectedLine> readLine(String line) {
  String[] fields = line.split(";");
  if (fields.length != 3) {
    var error = new WrongFieldCount(fields.length);
    return Result.err(new RejectedLine(line, NonEmptyList.of(error)));
  }
  return movement(fields[0], fields[1], fields[2])
      .mapError(errors -> new RejectedLine(line, errors));
}

static Result<List<Movement>, NonEmptyList<RejectedLine>> readFile(
    List<String> lines) {
  return Result.traverseAll(lines, line -> readLine(line));
}
```

## Accept the good lines

`readFile` accepts the file only when every line is valid. To keep the valid lines and send the others back, use `partition`:

```java
public static void main(String[] args) {
  var file =
      List.of(
          "INCLUSION;M-001;BASIC",
          "INCLUDE;001;GOLD",
          "EXCLUSION;M-002;PREMIUM",
          "EXCLUSION");

  switch (readFile(file)) {
    case Result.Ok(var movements) ->
        System.out.println("accepted " + movements.size());
    case Result.Err(var rejected) ->
        System.out.println("rejected, bad lines: " + rejected.size());
  }

  var lines = Result.partition(file.stream().map(line -> readLine(line)).toList());
  lines.values().forEach(System.out::println);
  for (var rejected : lines.errors()) {
    System.out.println(rejected.line());
    rejected.errors().forEach(error -> System.out.println("  " + error));
  }
}
```

```text output
rejected, bad lines: 2
Movement[type=INCLUSION, memberId=M-001, plan=BASIC]
Movement[type=EXCLUSION, memberId=M-002, plan=PREMIUM]
INCLUDE;001;GOLD
  UnknownType[code=INCLUDE]
  InvalidId[id=001]
  UnknownPlan[plan=GOLD]
EXCLUSION
  WrongFieldCount[count=1]
```

## Collections that are never empty

`NonEmptyList`, `NonEmptySet` and `NonEmptyMap` are useful outside errors too. A pre-invoice with no lines makes no sense, so its type can rule that out. `from` gives an `Optional`, which makes you decide once what an empty collection means:

```java
static Result<NonEmptyList<Movement>, String> batch(List<Movement> movements) {
  return Result.fromOptional(NonEmptyList.from(movements), () -> "nothing to send");
}
```

`toNonEmptySet` and `toNonEmptyList` move between the two without asking again whether they are empty. The plans of a batch keep the order in which they first appear:

```java
static NonEmptySet<String> plans(NonEmptyList<Movement> batch) {
  return batch.map(Movement::plan).toNonEmptySet();
}
```
