package dev.kyut.dsl.registry;

import dev.kyut.dsl.core.RuleSet;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

public class InMemoryRuleRegistry implements RuleRegistry {
    private final AtomicReference<RuleSet> ruleSetRef = new AtomicReference<>(RuleSet.empty());

    @Override
    public RuleSet getRuleSet() {
        return ruleSetRef.get();
    }

    @Override
    public void replace(RuleSet ruleSet) {
        ruleSetRef.set(Objects.requireNonNull(ruleSet, "ruleSet cannot be null"));
    }
}
