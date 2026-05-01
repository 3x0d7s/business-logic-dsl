package dev.kyut.dsl.builder;

public final class Rules {
    private Rules() {
    }

    public static RuleBuilder rule(String name) {
        return new RuleBuilder(name);
    }

    public static RuleSetBuilder ruleSet() {
        return new RuleSetBuilder();
    }
}
