package dev.kyut.dsl.ast;

import java.util.List;

public record RuleSetNode(ContextSchema schema, List<RuleNode> rules, List<TestCaseNode> tests) {
    public RuleSetNode {
        schema = schema == null ? ContextSchema.none() : schema;
        rules = List.copyOf(rules);
        tests = List.copyOf(tests);
    }

    public RuleSetNode(List<RuleNode> rules) {
        this(ContextSchema.none(), rules, List.of());
    }
}
