package dev.kyut.dsl.testing;

import dev.kyut.dsl.ast.TestCaseNode;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.ExecutionOptions;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.engine.RuleEngineReport;
import dev.kyut.dsl.engine.RuleExecutionResult;
import dev.kyut.dsl.registry.InMemoryRuleRegistry;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Executes the {@code test ... given ... expect ... [with ...]} blocks of a rule file in dry-run mode: bean actions
 * are never invoked, decisions ({@code set}) are applied to the test context and compared with the expected values.
 * A rule file is thus verified against its own specification before activation.
 */
public class RuleSetTestRunner {

    public List<TestCaseResult> run(RuleSet ruleSet, List<TestCaseNode> tests) {
        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(ruleSet);
        RuleEngine engine = new RuleEngine(registry);
        return tests.stream().map(test -> {
            RuleContext context = RuleContext.from(test.given());
            RuleEngineReport report = engine.execute(context, ExecutionOptions.simulation());
            Set<String> fired = report.results().stream()
                    .filter(RuleExecutionResult::fired)
                    .map(RuleExecutionResult::ruleName)
                    .collect(Collectors.toSet());
            java.util.Map<String, Object> actualValues = new java.util.LinkedHashMap<>();
            test.expectedValues().keySet().forEach(k -> actualValues.put(k, context.get(k)));
            return new TestCaseResult(test.name(), Set.copyOf(test.expectedRules()), fired, report,
                    test.expectedValues(), actualValues);
        }).toList();
    }
}
