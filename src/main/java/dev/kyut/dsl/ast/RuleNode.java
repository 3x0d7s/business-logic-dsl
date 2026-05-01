package dev.kyut.dsl.ast;

import java.util.List;

public record RuleNode(String name, String conditionExpression, List<ActionNode> actions) {
    public RuleNode {
        actions = List.copyOf(actions);
    }
}
