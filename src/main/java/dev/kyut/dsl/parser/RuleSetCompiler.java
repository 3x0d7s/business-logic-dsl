package dev.kyut.dsl.parser;

import dev.kyut.dsl.action.BeanMethodAction;
import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.action.ContextValueRef;
import dev.kyut.dsl.ast.ActionNode;
import dev.kyut.dsl.ast.RuleNode;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.condition.SpelCondition;

import java.util.List;

public class RuleSetCompiler {
    private final BeanResolver beanResolver;

    public RuleSetCompiler(BeanResolver beanResolver) {
        this.beanResolver = beanResolver;
    }

    public RuleSet compile(RuleSetNode node) {
        List<Rule> rules = node.rules().stream().map(this::compileRule).toList();
        return new RuleSet(rules);
    }

    private Rule compileRule(RuleNode node) {
        List<Action> actions = node.actions().stream()
                .map(this::compileAction)
                .toList();
        return new Rule(node.name(), new SpelCondition(node.conditionExpression()), actions);
    }

    private Action compileAction(ActionNode node) {
        Object[] args = node.arguments().stream()
                .map(this::coerceLiteral)
                .toArray();
        return BeanMethodAction.of(node.beanName(), node.methodName(), beanResolver, args);
    }

    private Object coerceLiteral(String value) {
        if (value.startsWith("#") && value.length() > 1) {
            return new ContextValueRef(value.substring(1));
        }
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        if (value.matches("^-?\\d+$")) {
            return Long.parseLong(value);
        }
        if (value.matches("^-?\\d+\\.\\d+$")) {
            return Double.parseDouble(value);
        }
        return value;
    }
}
