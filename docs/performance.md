# Performance

`ComparisonBenchmark` writes one rule four ways and rejects an input that breaks it, as most expected failures do. On an Intel Core i5-12400F with JDK 25, `make bench BENCH_ARGS="ComparisonBenchmark -wi 3 -i 5"` gave:

| Way | Accepted, ns | Rejected, ns | Rejected, bytes allocated |
|---|---|---|---|
| `Result` | 2.3 | 3.8 | 32 |
| Vavr `Either` | 2.0 | 3.8 | 32 |
| exception | 0.4 | 492 | 728 |
| `Optional` | 2.0 | 0.8 | 0, and the reason is lost |

A result costs what an `Either` costs. Rejecting with an exception costs about 130 times more, most of it to fill the stack trace. The numbers vary with the machine; run the benchmark on yours before relying on them.

Time varies with the machine; the bytes an operation allocates do not. CI runs `make bench-alloc` on JDK 25 and fails when an operation of `ResultBenchmark` allocates more than its baseline.
