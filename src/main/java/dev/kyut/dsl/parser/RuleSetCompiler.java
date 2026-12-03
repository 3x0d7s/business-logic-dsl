package dev.kyut.dsl.parser;

import dev.kyut.dsl.action.BeanMethodAction;
import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.ast.ActionNode;
import dev.kyut.dsl.ast.RuleNode;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.condition.ExprCondition;
import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.expr.Expr;

import java.util.List;
import java.util.Objects;

/** Translates the AST into executable rules: conditions into {@link ExprCondition}, actions into {@link BeanMethodAction}. */
public class RuleSetCompiler {
    private final BeanResolver beanResolver;

    public RuleSetCompiler(BeanResolver beanResolver) {
        this.beanResolver = Objects.requireNonNull(beanResolver, "beanResolver cannot be null");
    }

    public BeanResolver beanResolver() {
        return beanResolver;
    }

    public RuleSet compile(RuleSetNode node) {
        List<Rule> rules = node.rules().stream().map(this::compileRule).toList();
        return new RuleSet(rules);
    }

    public Rule compileRule(RuleNode node) {
        List<Action> actions = node.actions().stream()
                .map(this::compileAction)
                .toList();
        return new Rule(node.name(), new ExprCondition(node.condition()), actions,
                node.priority(), node.stop(), node.description());
    }

    private Action compileAction(ActionNode node) {
        if (node.isAssignment()) {
            return new dev.kyut.dsl.action.SetValueAction(node.assignTo(), node.arguments().get(0));
        }
        Object[] args = node.arguments().stream()
                .map(arg -> arg instanceof Expr.Literal literal ? literal.value() : arg)
                .toArray();
        return BeanMethodAction.of(node.beanName(), node.methodName(), beanResolver, args);
    }
}
