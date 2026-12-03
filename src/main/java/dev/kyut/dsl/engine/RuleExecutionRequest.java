package dev.kyut.dsl.engine;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleContext;

/**
 * @param dryRun  evaluate conditions only, do not execute actions ("what-if" simulation)
 * @param explain record an evaluation trace of the condition
 */
public record RuleExecutionRequest(Rule rule, RuleContext context, boolean dryRun, boolean explain) {
    public RuleExecutionRequest(Rule rule, RuleContext context) {
        this(rule, context, false, false);
    }
}
