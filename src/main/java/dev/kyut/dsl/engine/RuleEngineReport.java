package dev.kyut.dsl.engine;

import java.util.List;

public record RuleEngineReport(List<RuleExecutionResult> results) {
    public RuleEngineReport {
        results = List.copyOf(results);
    }

    public long matchedRules() {
        return results.stream().filter(RuleExecutionResult::matched).count();
    }
}
