package dev.kyut.dsl.core;

import java.util.List;
import java.util.Objects;

/**
 * Executable rule.
 *
 * @param priority    rules with a higher priority are evaluated first (declaration order breaks ties)
 * @param stopOnMatch when the rule fires, evaluation of the remaining rules is stopped
 */
public record Rule(
        String name,
        Condition condition,
        List<Action> actions,
        int priority,
        boolean stopOnMatch,
        String description
) {
    public Rule {
        Objects.requireNonNull(name, "name cannot be null");
        Objects.requireNonNull(condition, "condition cannot be null");
        actions = List.copyOf(actions);
    }

    public Rule(String name, Condition condition, List<Action> actions) {
        this(name, condition, actions, 0, false, null);
    }
}
