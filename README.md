# business-logic-dsl

A lightweight Java DSL engine for externalizing business rules from application code.

The project supports two complementary styles:

- **Internal DSL**: define rules with Java objects/builders.
- **External DSL**: define rules in text (`.dsl`) and parse them with ANTLR.

Both styles are compiled into the same runtime model and executed by the same `RuleEngine`.

## Goals

- Keep business rules outside hardcoded service logic.
- Reuse existing Spring beans/services as rule actions.
- Start with a minimal, testable core and evolve incrementally.

## Architecture

Main flow:

1. DSL source (Java builder or text DSL)
2. Parse/build into AST/runtime model (`RuleSet`)
3. Store active rules in `RuleRegistry`
4. Execute with `RuleEngine` and `RuleContext`

Key modules:

- `dev.kyut.dsl.core` - `Rule`, `RuleSet`, `Condition`, `Action`, `RuleContext`
- `dev.kyut.dsl.builder` - Internal DSL builders
- `dev.kyut.dsl.parser` - ANTLR parser + AST builder + compiler
- `dev.kyut.dsl.loader` - Load/compile/replace active rule sets
- `dev.kyut.dsl.registry` - In-memory runtime storage
- `dev.kyut.dsl.engine` - Execution pipeline (chain-of-responsibility)
- `dev.kyut.dsl.spring` - Spring configuration beans

## ANTLR setup

Canonical grammar path:

- `src/main/antlr4/dev/kyut/dsl/antlr/BusinessLogicDsl.g4`

Maven plugin:

- `org.antlr:antlr4-maven-plugin` (configured in `pom.xml`)
- Generates lexer/parser classes during build under `target/generated-sources/antlr4`

Important:

- Runtime code **does not read `.g4` files directly**.
- Runtime uses generated Java classes (`BusinessLogicDslLexer`, `BusinessLogicDslParser`).

## Text DSL (grammar v2)

```text
context {                                   // optional schema -> static type checking
    voucherPrice: number, customerTier: string, ordersCount: number,
    hotDeal: boolean, daysBeforeStart: number
}

rule HotTourDiscount priority 100 description "not combined with other discounts"
when #hotDeal and #daysBeforeStart <= 7
then pricing.applyDiscount(30, "HOT_TOUR")
stop                                        // lower-priority rules are not evaluated

rule VipDiscount priority 50
when #customerTier == "VIP" and #voucherPrice >= 1000
then pricing.applyDiscount(15, "VIP")

rule LockAfterFailures                      // decision: the caller reads #blockMinutes afterwards
when #failedAttempts >= 3
then set #blockMinutes = 5

rule FlagUrgent
when #title != null and #title.toUpperCase().startsWith("URGENT")
then audit.flag(#voucherPrice * 0.9, "x")   // arguments are expressions

// executable specification, checked on every load
test VipBigOrder
    given customerTier = "VIP", voucherPrice = 1800, ordersCount = 6, hotDeal = false, daysBeforeStart = 30
    expect VipDiscount
test ThirdFailure given failedAttempts = 3 expect LockAfterFailures with blockMinutes = 5
```

Expression language (own sandboxed interpreter, no raw SpEL):

| Construct | Example |
|---|---|
| logic | `and or not`, `&& \|\| !`, parentheses |
| comparison | `== != > >= < <=` (numbers compared exactly as `BigDecimal`) |
| arithmetic | `+ - * / %`, string concatenation with `+` |
| membership | `#tier in ["GOLD", "VIP"]`, `not in` |
| navigation | `#order.customer.tier` (map keys, record components, getters), null-safe |
| methods | whitelisted only: `toUpperCase toLowerCase trim length isEmpty isBlank startsWith endsWith contains equalsIgnoreCase matches substring` (string), `size isEmpty contains` (list), `size isEmpty containsKey get` (map), `abs round` (number) |
| literals | numbers, `"..."`/`'...'` strings, `true false null`, bare `IDENTIFIER` = string (v1 compatibility) |

v1 rule files (Travel Agency, Ordo) parse without changes; see `src/test/resources/compat`.

## Static analysis (`RuleSetAnalyzer`)

Runs on every load; errors block activation, warnings are logged (or block, with `LoaderPolicy(failOnWarnings = true)`).

| Code | Severity | Finding |
|---|---|---|
| `SYNTAX` | error | syntax error with line:column (all errors, no silent recovery) |
| `UNKNOWN_VARIABLE`, `TYPE_MISMATCH`, `CONDITION_NOT_BOOLEAN`, `METHOD_NOT_ALLOWED` | error | type checking against `context` |
| `UNKNOWN_BEAN`, `UNKNOWN_METHOD`, `ACTION_ARITY`, `ACTION_ARGUMENT_TYPE` | error | `then` clauses verified against real beans at load time |
| `DEAD_RULE` | warning | condition is unsatisfiable |
| `UNREACHABLE_RULE` | warning | higher-precedence `stop` rules always fire first |
| `CONFLICT` | warning | two rules can fire together and call the same action with different arguments or `set` the same variable to different values; a concrete counter-example context is generated and verified |
| `DUPLICATE_RULE` | warning | identical condition and actions |
| `TEST_FAILED` | error | an embedded `test` block failed |

Method: conditions are converted to disjunctive normal form over an abstract domain (numeric intervals,
finite value sets, exclusions, nullness, opaque atoms). For each rule the analyzer builds its *effective
condition* `cond and not cond(S1) and ... and not cond(Sk)` where `Si` are higher-precedence rules with `stop`,
which models the engine's conflict resolution. Emptiness of an over-approximation proves `DEAD_RULE` /
`UNREACHABLE_RULE` (no false alarms); non-empty intersections give `CONFLICT` with a witness that is re-checked
by the interpreter.

Example (`src/test/resources/examples/pricing-rules-with-defects.dsl`):

```text
WARNING [CONFLICT] at 23:0 rule LoyalCustomerDiscount: rules 'VipDiscount' and 'LoyalCustomerDiscount' can fire together ...
      example context: {customerTier = "VIP", hotDeal = false, ordersCount = 5, voucherPrice = 1000}
WARNING [UNREACHABLE_RULE] at 28:0 rule LastMinuteDeal: ... a higher-precedence rule with 'stop' fires first (HotTourDiscount)
WARNING [DEAD_RULE] at 33:0 rule FamilyTourBonus: condition '... (#voucherPrice > 2000)) and (#voucherPrice < 1500)' can never be true
```

## Engine

- priorities (`priority N`, higher first, declaration order breaks ties), `stop`, strategies `ALL_MATCHES` / `FIRST_MATCH`;
- error isolation: a failing condition/action is reported as `FAILED`, other rules still run (`FAIL_FAST` optional);
- guard mode `engine.enforce(ctx)`: pre-condition rules can reject an operation by calling an action that throws a
  domain exception (e.g. `policy.reject("Only future trainings can be cancelled")`); the exception reaches the
  caller unchanged, so existing `@ExceptionHandler`s keep working;
- `engine.explain(ctx)` - evaluation trace of every sub-condition:

```text
NOT_MATCHED LoyalCustomerDiscount
    [-] (#ordersCount >= 5) and (#customerTier == "GOLD")
      [+] #ordersCount >= 5   (6 >= 5)
      [-] #customerTier == "GOLD"   ("VIP" == "GOLD")
```

- `engine.simulate(ctx)` - dry run ("what-if"), actions are not executed;
- action arguments are expressions and are converted to parameter types (`int`, `long`, `BigDecimal`, enums, ...),
  overloads are resolved by argument types.

## Rule lifecycle

- `RuleSetManager.loadAndReplace*` activates a rule set only after parse + analysis + embedded tests succeed;
  on failure the active rules stay unchanged;
- `RuleSetManager.check(source)` validates without activation (e.g. for a CI step or an admin UI);
- `VersionedRuleRegistry` keeps the history (version, time, origin, SHA-256 of the source) and supports `rollback()`.

## Tools and examples

- `dev.kyut.dsl.cli.DslLint` - command-line linter for `.dsl` files (exit code for CI);
- `dev.kyut.dsl.example.PricingExample` (test sources) - end-to-end demo: analysis of a faulty draft, activation of
  the fixed policy, explained decision, simulation, rejected hot-reload;
- `dev.kyut.dsl.bench.EngineBenchmark` (test sources) - performance of DSL v2 vs. SpEL vs. hand-written Java.

```bash
mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=dev.kyut.dsl.example.PricingExample
mvn -q test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=dev.kyut.dsl.bench.EngineBenchmark
mvn -q compile exec:java -Dexec.mainClass=dev.kyut.dsl.cli.DslLint -Dexec.args="path/to/rules.dsl"
```

Indicative benchmark (Java 21, 2 vCPU VM; rerun on your machine):

| rules | load (parse+analyze+compile), ms | engine DSL v2, us/event | SpEL conditions, us/event | hand-written Java, us/event |
|---:|---:|---:|---:|---:|
| 10 | 12.6 | 4.4 | 7.5 | 0.46 |
| 100 | 32.6 | 24.2 | 75.6 | 0.89 |
| 1000 | 1944 | 163 | 810 | 3.2 |

## Spring integration

`BusinessLogicDslConfiguration` registers `BeanResolver` (`SpringBeanResolver`), `RuleSetParser`,
`RuleSetCompiler`, `RuleSetAnalyzer` (bound to the Spring context, so `then` clauses are checked against real
beans), `RuleSetLoader`, `RuleRegistry` (`VersionedRuleRegistry`), `RuleEngine` and `RuleSetManager`.
The public API used by the Travel Agency and Ordo integrations is unchanged.

## Build and test

```bash
mvn clean test
```

## Current limitations

- Static analysis is quadratic in the number of rules (about 2 s for 1000 rules), it runs once per load.
- Conflict detection is syntactic on actions (same `bean.method`, different arguments); it does not know the
  semantics of the actions.
- Atoms such as `#a > #b` or method calls are treated as opaque symbols (sound, but less precise).
- No file watcher; reload is triggered explicitly (e.g. the `/internal/dsl/reload` endpoint in the integrations).
