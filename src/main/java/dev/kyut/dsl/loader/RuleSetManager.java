package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.registry.RuleRegistry;

import java.util.Objects;

public class RuleSetManager {
    private final RuleSetLoader loader;
    private final RuleRegistry registry;

    public RuleSetManager(RuleSetLoader loader, RuleRegistry registry) {
        this.loader = Objects.requireNonNull(loader, "loader cannot be null");
        this.registry = Objects.requireNonNull(registry, "registry cannot be null");
    }

    public RuleSet loadAndReplace(String source) {
        RuleSet ruleSet = loader.load(source);
        registry.replace(ruleSet);
        return ruleSet;
    }
}
