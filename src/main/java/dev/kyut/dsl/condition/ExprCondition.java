package dev.kyut.dsl.condition;

import dev.kyut.dsl.core.Condition;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.expr.Explanation;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.ExpressionEvaluator;

import java.util.Objects;

/** Condition compiled from the DSL; evaluated by the sandboxed {@link ExpressionEvaluator}. */
public final class ExprCondition implements Condition {
    private final Expr expression;

    public ExprCondition(Expr expression) {
        this.expression = Objects.requireNonNull(expression, "expression cannot be null");
    }

    public Expr expression() {
        return expression;
    }

    @Override
    public boolean evaluate(RuleContext context) {
        return ExpressionEvaluator.test(expression, context.asMap());
    }

    @Override
    public Explanation explain(RuleContext context) {
        return ExpressionEvaluator.explain(expression, context.asMap());
    }

    @Override
    public String toString() {
        return expression.render();
    }
}
