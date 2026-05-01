package dev.kyut.dsl.registry;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleSet;

import java.util.List;

public interface RuleRegistry {
    RuleSet getRuleSet();

    default List<Rule> getRules() {
        return getRuleSet().rules();
    }

    void replace(RuleSet ruleSet);
}
