package dev.kyut.dsl.builder;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class RuleSetBuilder {
    private final List<Rule> rules = new ArrayList<>();

    public RuleSetBuilder rule(String name, Consumer<RuleBuilder> spec) {
        RuleBuilder builder = new RuleBuilder(name);
        spec.accept(builder);
        rules.add(builder.build());
        return this;
    }

    public RuleSetBuilder addRule(Rule rule) {
        rules.add(Objects.requireNonNull(rule, "rule cannot be null"));
        return this;
    }

    public RuleSet build() {
        return new RuleSet(rules);
    }
}
