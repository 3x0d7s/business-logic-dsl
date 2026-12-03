package dev.kyut.dsl.registry;

import dev.kyut.dsl.core.RuleSet;

import java.time.Instant;

/**
 * One activated revision of the rules.
 *
 * @param checksum SHA-256 of the DSL text (or {@code null} for rule sets built in Java)
 */
public record RuleSetVersion(int version, Instant activatedAt, String origin, String checksum, RuleSet ruleSet) {
    public int ruleCount() {
        return ruleSet.rules().size();
    }
}
