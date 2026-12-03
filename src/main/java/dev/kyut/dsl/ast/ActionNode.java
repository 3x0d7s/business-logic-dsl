package dev.kyut.dsl.ast;

import dev.kyut.dsl.expr.Expr;

import java.util.List;
import java.util.stream.Collectors;

/**
 * A {@code then} item: either a bean call {@code bean.method(arg1, ...)} (arguments are DSL expressions)
 * or a decision {@code set #variable = expression} ({@link #assignTo()} is not {@code null}).
 */
public record ActionNode(String beanName, String methodName, List<Expr> arguments, SourcePosition position,
                         String assignTo) {
    public ActionNode {
        arguments = List.copyOf(arguments);
        position = position == null ? SourcePosition.UNKNOWN : position;
    }

    public ActionNode(String beanName, String methodName, List<Expr> arguments, SourcePosition position) {
        this(beanName, methodName, arguments, position, null);
    }

    public static ActionNode assign(String variable, Expr value, SourcePosition position) {
        return new ActionNode(null, null, List.of(value), position, variable);
    }

    public boolean isAssignment() {
        return assignTo != null;
    }

    /** Identity of the action target used for conflict detection: {@code bean.method} or {@code set #var}. */
    public String target() {
        return isAssignment() ? "set #" + assignTo : beanName + "." + methodName;
    }

    public String render() {
        if (isAssignment()) {
            return "set #" + assignTo + " = " + arguments.get(0).render();
        }
        return beanName + "." + methodName + "("
                + arguments.stream().map(Expr::render).collect(Collectors.joining(", ")) + ")";
    }
}
