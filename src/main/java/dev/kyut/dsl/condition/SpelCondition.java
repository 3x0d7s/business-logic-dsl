package dev.kyut.dsl.condition;

import dev.kyut.dsl.core.Condition;
import dev.kyut.dsl.core.RuleContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;

import java.util.Objects;

/**
 * Condition written in raw SpEL, kept for programmatic (internal DSL) use.
 * <p>
 * Uses {@link SimpleEvaluationContext} instead of {@code StandardEvaluationContext}: type references
 * ({@code T(java.lang.Runtime)}), constructors and bean references are not available, which closes
 * the well-known SpEL injection vector. The text DSL no longer uses this class: conditions are compiled
 * to {@link ExprCondition}.
 */
public class SpelCondition implements Condition {
    private final Expression expression;

    public SpelCondition(String expressionText) {
        Objects.requireNonNull(expressionText, "expressionText cannot be null");
        ExpressionParser parser = new SpelExpressionParser();
        this.expression = parser.parseExpression(expressionText);
    }

    @Override
    public boolean evaluate(RuleContext context) {
        SimpleEvaluationContext evalContext = SimpleEvaluationContext.forReadOnlyDataBinding().build();
        context.asMap().forEach(evalContext::setVariable);
        Boolean result = expression.getValue(evalContext, Boolean.class);
        return Boolean.TRUE.equals(result);
    }
}
