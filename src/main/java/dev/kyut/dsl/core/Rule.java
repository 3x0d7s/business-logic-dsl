package dev.kyut.dsl.core;

import java.util.List;
import java.util.Objects;

public record Rule(
        String name,
        Condition condition,
        List<Action> actions
) {
    public Rule {
        Objects.requireNonNull(name, "name cannot be null");
        Objects.requireNonNull(condition, "condition cannot be null");
        actions = List.copyOf(actions);
    }
}
