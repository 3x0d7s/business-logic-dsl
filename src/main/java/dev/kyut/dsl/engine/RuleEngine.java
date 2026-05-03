package dev.kyut.dsl.engine;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.registry.RuleRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class RuleEngine {
    private static final Logger log = LoggerFactory.getLogger(RuleEngine.class);

    private final RuleRegistry ruleRegistry;
    private final DefaultRuleExecutionPipeline pipeline;

    public RuleEngine(RuleRegistry ruleRegistry) {
        this(ruleRegistry, new DefaultRuleExecutionPipeline());
    }

    public RuleEngine(RuleRegistry ruleRegistry, DefaultRuleExecutionPipeline pipeline) {
        this.ruleRegistry = ruleRegistry;
        this.pipeline = pipeline;
    }

    public RuleEngineReport execute(RuleContext context) {
        List<RuleExecutionResult> results = new ArrayList<>();
        for (Rule rule : ruleRegistry.getRules()) {
            RuleExecutionResult result = pipeline.execute(new RuleExecutionRequest(rule, context));
            results.add(result);
            log.debug("Rule '{}' matched={}, actionsExecuted={}",
                    result.ruleName(), result.matched(), result.actionsExecuted());
        }
        return new RuleEngineReport(results);
    }
}
