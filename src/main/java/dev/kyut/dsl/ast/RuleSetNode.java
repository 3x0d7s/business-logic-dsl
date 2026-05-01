package dev.kyut.dsl.ast;

import java.util.List;

public record RuleSetNode(List<RuleNode> rules) {
    public RuleSetNode {
        rules = List.copyOf(rules);
    }
}
