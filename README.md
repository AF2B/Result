# Result

`Result<T, E>` para Java 21: sucesso ou erro como valor, com `switch` exaustivo. Sem dependências em execução.

## Uso

```java
sealed interface AgeError {}
record NotANumber(String text) implements AgeError {}
record Negative(int value) implements AgeError {}

static Result<Integer, AgeError> parseAge(String text) {
  return Result.attempt(NumberFormatException.class, () -> Integer.parseInt(text))
      .<AgeError>mapError(thrown -> new NotANumber(text))
      .flatMap(age -> age < 0 ? Result.err(new Negative(age)) : Result.ok(age));
}

static String describe(Result<Integer, AgeError> result) {
  return switch (result) {
    case Result.Ok<Integer, AgeError>(var age) -> "age " + age;
    case Result.Err<Integer, AgeError>(var error) ->
        switch (error) {
          case NotANumber(var text) -> "not a number: " + text;
          case Negative(var value) -> "negative: " + value;
        };
  };
}
```

Nenhum `switch` tem `default`. Um caso novo em `AgeError` quebra a compilação até ser tratado.

## Operações

| Grupo | Métodos |
|---|---|
| criar | `ok`, `err`, `fromOptional`, `attempt` |
| transformar | `map`, `mapError`, `flatMap` |
| consumir | `fold`, `getOrElse`, `toOptional` |
| recuperar | `recover`, `orElse` |
| coleções | `sequence`, `traverse` |

- Valores e erros nunca são `null`.
- `toOptional` descarta o erro.
- `attempt` captura só a exceção esperada. As demais continuam subindo.
- `sequence` e `traverse` param no primeiro erro.

## Desenvolvimento

Requisitos: JDK 21 ou mais novo, Maven e `make`.

| Comando | O que faz |
|---|---|
| `make build` | compila; aviso quebra o build |
| `make test` | roda os testes |
| `make docs` | gera o Javadoc; aviso quebra o build |
| `make check` | compila do zero, testa, empacota e gera o Javadoc |
| `make install` | instala no repositório Maven local |
| `make clean` | apaga o resultado do build |

Ainda não publicada no Maven Central.

## Licença

MIT. Ver [LICENSE](LICENSE).
