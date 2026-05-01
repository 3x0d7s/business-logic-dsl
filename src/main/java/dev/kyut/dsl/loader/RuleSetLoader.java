package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;

public interface RuleSetLoader {
    RuleSet load(String source);
}
