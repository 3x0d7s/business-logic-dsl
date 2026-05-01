package dev.kyut.dsl.builder;

import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.core.Condition;
import dev.kyut.dsl.core.Rule;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class RuleBuilder {
    private final String name;
    private Condition condition = context -> true;
    private final List<Action> actions = new ArrayList<>();

    RuleBuilder(String name) {
        this.name = Objects.requireNonNull(name, "name cannot be null");
    }

    public RuleBuilder when(Condition condition) {
        this.condition = Objects.requireNonNull(condition, "condition cannot be null");
        return this;
    }

    public RuleBuilder then(Action action) {
        this.actions.add(Objects.requireNonNull(action, "action cannot be null"));
        return this;
    }

    public Rule build() {
        if (actions.isEmpty()) {
            throw new IllegalStateException("Rule '%s' must have at least one action".formatted(name));
        }
        return new Rule(name, condition, actions);
    }
}
