package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleSet;

import java.util.HashSet;
import java.util.Set;

public class DefaultRuleSetValidator implements RuleSetValidator {
    @Override
    public void validate(RuleSet ruleSet) {
        Set<String> names = new HashSet<>();
        for (Rule rule : ruleSet.rules()) {
            if (!names.add(rule.name())) {
                throw new RuleSetValidationException("Duplicate rule name: " + rule.name());
            }
            if (rule.actions().isEmpty()) {
                throw new RuleSetValidationException("Rule '%s' does not contain actions".formatted(rule.name()));
            }
        }
    }
}
