# Guides

The [README](../README.md) shows each part of the library on its own. These guides show how the parts work together, on one problem each.

| Guide | Read it when |
|---|---|
| [Designing errors](designing-errors.md) | you choose the error type of a module, and how much detail it carries |
| [Asynchronous steps](asynchronous-steps.md) | steps run on other threads, and you choose between waiting for all and stopping at the first error |
| [Moving from exceptions](moving-from-exceptions.md) | a code base throws for expected failures, and you change it one module at a time |

The [example application](../examples) closes the pre-invoice of a billing period, with retries, metrics and error context; `make examples` builds it and runs its tests.

Every Java example of these guides is compiled by `make check`.
