package dev.kyut.dsl.engine;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleContext;

public record RuleExecutionRequest(Rule rule, RuleContext context) {
}
