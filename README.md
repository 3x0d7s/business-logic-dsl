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

## Text DSL example

```text
rule DiscountRule
when #amount > 1000
then pricingActions.applyDiscount(10)
```

Current syntax supports:

- `rule <name>`
- `when <expression>`
- `then <beanName>.<methodName>(arg1, arg2, ...)`

Condition expressions are currently evaluated via SpEL.

## Internal DSL example

```java
RuleSet rules = Rules.ruleSet()
    .rule("HighAmountRule", rule -> rule
        .when(ctx -> (Integer) ctx.require("amount") > 1000)
        .then(ctx -> System.out.println("Rule matched")))
    .build();
```

## Parsing and loading pipeline

### 1) Parse text into AST

- `AntlrRuleSetParser` builds lexer/parser and delegates to `RuleSetAstBuilder`.

### 2) Compile AST into runtime rules

- `RuleSetCompiler` creates:
  - `SpelCondition` for `when`
  - `BeanMethodAction` for `then`

### 3) Load and activate rules

- `DefaultRuleSetLoader.load(String source)` -> returns `RuleSet`
- `RuleSetManager.loadAndReplace(String source)` -> replaces active set in `RuleRegistry`

### 4) Execute rules

- `RuleEngine.execute(RuleContext context)` iterates active rules and runs pipeline steps:
  - `ContextValidationStep`
  - `ConditionEvaluationStep`
  - `ActionExecutionStep`

## Spring integration

`BusinessLogicDslConfiguration` registers:

- `BeanResolver` (`SpringBeanResolver`)
- `RuleSetParser` (`AntlrRuleSetParser`)
- `RuleSetCompiler`
- `RuleSetLoader`
- `RuleRegistry` (`InMemoryRuleRegistry`)
- `RuleEngine`
- `RuleSetManager`

This allows actions to invoke existing Spring services by bean name.

## Build and test

```bash
mvn clean test
```

## Current limitations (intentional for skeleton stage)

- No file watcher/hot reload yet.
- Condition grammar is minimal and forwarded to SpEL.
- Method overload resolution in `BeanMethodAction` is basic (by name + arg count).
- No rule versioning/persistence yet.

## Suggested next steps

1. Add `rules/*.dsl` classpath loader.
2. Add AOP logging around `RuleEngine.execute`.
3. Add event-driven triggers in target Spring applications.
4. Add stronger action argument typing and safer expression sandboxing.
