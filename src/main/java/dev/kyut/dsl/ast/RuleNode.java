package dev.kyut.dsl.ast;

import dev.kyut.dsl.expr.Expr;

import java.util.List;
import java.util.Objects;

public record RuleNode(
        String name,
        int priority,
        String description,
        Expr condition,
        List<ActionNode> actions,
        boolean stop,
        SourcePosition position
) {
    public RuleNode {
        Objects.requireNonNull(name, "name cannot be null");
        Objects.requireNonNull(condition, "condition cannot be null");
        actions = List.copyOf(actions);
        position = position == null ? SourcePosition.UNKNOWN : position;
    }

    /** Canonical text of the condition (kept for compatibility with v1 API). */
    public String conditionExpression() {
        return condition.render();
    }
}
