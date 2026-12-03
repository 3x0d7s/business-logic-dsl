package dev.kyut.dsl.action;

import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.ExpressionEvaluator;

import java.util.Objects;

/**
 * Decision action {@code set #variable = expression}: stores the value in the rule context, where the calling
 * service reads it after execution. It has no external side effects, so it also runs in dry-run mode.
 */
public final class SetValueAction implements Action, PureAction {
    private final String variable;
    private final Expr value;

    public SetValueAction(String variable, Expr value) {
        this.variable = Objects.requireNonNull(variable, "variable cannot be null");
        this.value = Objects.requireNonNull(value, "value cannot be null");
    }

    public String variable() {
        return variable;
    }

    @Override
    public void execute(RuleContext context) {
        context.put(variable, ExpressionEvaluator.evaluate(value, context.asMap()));
    }

    @Override
    public String toString() {
        return "set #" + variable + " = " + value.render();
    }
}
