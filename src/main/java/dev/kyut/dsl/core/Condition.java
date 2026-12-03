package dev.kyut.dsl.core;

import dev.kyut.dsl.expr.Explanation;

@FunctionalInterface
public interface Condition {
    boolean evaluate(RuleContext context);

    /**
     * Evaluation trace for explainability. Conditions written as Java lambdas cannot be introspected
     * and return {@code null}; conditions compiled from the DSL return a full trace.
     */
    default Explanation explain(RuleContext context) {
        return null;
    }
}
