package dev.kyut.dsl.condition;

import dev.kyut.dsl.core.Condition;
import dev.kyut.dsl.core.RuleContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.util.Objects;

public class SpelCondition implements Condition {
    private final Expression expression;

    public SpelCondition(String expressionText) {
        Objects.requireNonNull(expressionText, "expressionText cannot be null");
        ExpressionParser parser = new SpelExpressionParser();
        this.expression = parser.parseExpression(expressionText);
    }

    @Override
    public boolean evaluate(RuleContext context) {
        StandardEvaluationContext evalContext = new StandardEvaluationContext();
        context.asMap().forEach(evalContext::setVariable);
        Boolean result = expression.getValue(evalContext, Boolean.class);
        return Boolean.TRUE.equals(result);
    }
}
