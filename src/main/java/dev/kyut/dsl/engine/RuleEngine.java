package dev.kyut.dsl.engine;

import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.step.ErrorIsolationStep;
import dev.kyut.dsl.registry.RuleRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Forward rule engine.
 * <ol>
 *   <li>rules are ordered by priority (descending), declaration order breaks ties;</li>
 *   <li>each rule goes through the execution pipeline (validation → condition → actions);</li>
 *   <li>a rule declared with {@code stop} (or any rule in {@code FIRST_MATCH} mode) terminates evaluation
 *       when it fires; remaining rules are reported as {@code SKIPPED};</li>
 *   <li>failures are isolated per rule unless {@code FAIL_FAST} is requested.</li>
 * </ol>
 */
public class RuleEngine {
    private static final Logger log = LoggerFactory.getLogger(RuleEngine.class);

    private final RuleRegistry ruleRegistry;
    private final DefaultRuleExecutionPipeline pipeline;
    private final DefaultRuleExecutionPipeline isolatedPipeline;

    private volatile RuleSet orderedFor;
    private volatile List<Rule> ordered = List.of();

    public RuleEngine(RuleRegistry ruleRegistry) {
        this(ruleRegistry, new DefaultRuleExecutionPipeline());
    }

    public RuleEngine(RuleRegistry ruleRegistry, DefaultRuleExecutionPipeline pipeline) {
        this.ruleRegistry = ruleRegistry;
        this.pipeline = pipeline;
        List<RuleExecutionStep> steps = new ArrayList<>();
        steps.add(new ErrorIsolationStep());
        steps.addAll(pipeline.steps());
        this.isolatedPipeline = new DefaultRuleExecutionPipeline(steps);
    }

    public RuleEngineReport execute(RuleContext context) {
        return execute(context, ExecutionOptions.defaults());
    }

    /** Executes and records why each rule fired or not. */
    public RuleEngineReport explain(RuleContext context) {
        return execute(context, ExecutionOptions.defaults().withExplain(true));
    }

    /** Dry run: evaluates conditions with explanations, never executes actions. */
    public RuleEngineReport simulate(RuleContext context) {
        return execute(context, ExecutionOptions.simulation());
    }

    /**
     * Guard execution for pre-conditions of an operation: rules whose actions throw a domain exception
     * (e.g. {@code policy.reject("...")}) abort the call with that exception, unwrapped.
     */
    public RuleEngineReport enforce(RuleContext context) {
        return execute(context, ExecutionOptions.guard());
    }

    public RuleEngineReport execute(RuleContext context, ExecutionOptions options) {
        return execute(ruleRegistry.getRuleSet(), context, options);
    }

    /** Executes an explicit rule set (not necessarily the active one), e.g. for embedded tests. */
    public RuleEngineReport execute(RuleSet ruleSet, RuleContext context, ExecutionOptions options) {
        long start = System.nanoTime();
        List<RuleExecutionResult> results = new ArrayList<>();
        String stoppedBy = null;
        for (Rule rule : order(ruleSet)) {
            if (stoppedBy != null) {
                results.add(RuleExecutionResult.stopped(rule.name(), stoppedBy));
                continue;
            }
            long ruleStart = System.nanoTime();
            RuleExecutionRequest request = new RuleExecutionRequest(rule, context, options.dryRun(), options.explain());
            RuleExecutionResult result;
            if (options.failurePolicy() == ExecutionOptions.FailurePolicy.PROPAGATE) {
                result = pipeline.execute(request);
            } else if (options.failurePolicy() == ExecutionOptions.FailurePolicy.FAIL_FAST) {
                try {
                    result = pipeline.execute(request);
                } catch (RuntimeException e) {
                    throw new RuleExecutionException(rule.name(), e);
                }
            } else {
                result = isolatedPipeline.execute(request);
            }
            result = result.withDuration(System.nanoTime() - ruleStart);
            results.add(result);
            log.debug("Rule '{}' status={}, actionsExecuted={}", result.ruleName(), result.status(), result.actionsExecuted());
            if (result.fired() && (rule.stopOnMatch() || options.strategy() == ExecutionOptions.Strategy.FIRST_MATCH)) {
                stoppedBy = rule.name();
            }
        }
        return new RuleEngineReport(results, System.nanoTime() - start, options.dryRun());
    }

    private List<Rule> order(RuleSet ruleSet) {
        if (ruleSet == orderedFor) {
            return ordered;
        }
        List<Rule> sorted = new ArrayList<>(ruleSet.rules());
        sorted.sort(Comparator.comparingInt(Rule::priority).reversed()); // List.sort is stable
        if (ruleSet == ruleRegistry.getRuleSet()) {
            ordered = List.copyOf(sorted);
            orderedFor = ruleSet;
        }
        return sorted;
    }
}
