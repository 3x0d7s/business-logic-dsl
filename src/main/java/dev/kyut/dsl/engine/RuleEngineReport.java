package dev.kyut.dsl.engine;

import java.util.List;
import java.util.stream.Collectors;

public record RuleEngineReport(List<RuleExecutionResult> results, long durationNanos, boolean dryRun) {
    public RuleEngineReport {
        results = List.copyOf(results);
    }

    public RuleEngineReport(List<RuleExecutionResult> results) {
        this(results, 0, false);
    }

    /** Number of rules whose condition matched and whose actions ran (or would run in a dry run). */
    public long matchedRules() {
        return results.stream().filter(RuleExecutionResult::fired).count();
    }

    public List<String> firedRuleNames() {
        return results.stream().filter(RuleExecutionResult::fired).map(RuleExecutionResult::ruleName).toList();
    }

    public List<RuleExecutionResult> failures() {
        return results.stream().filter(r -> r.status() == RuleExecutionResult.Status.FAILED).toList();
    }

    public RuleExecutionResult result(String ruleName) {
        return results.stream().filter(r -> r.ruleName().equals(ruleName)).findFirst().orElse(null);
    }

    /** Human-readable report: one line per rule, plus the explanation tree when available. */
    public String format() {
        String body = results.stream().map(r -> {
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("%-11s %s", r.status(), r.ruleName()));
            if (r.error() != null) {
                sb.append("  -- ").append(r.error());
            }
            if (r.explanation() != null) {
                sb.append('\n').append(r.explanation().render().indent(4).stripTrailing());
            }
            return sb.toString();
        }).collect(Collectors.joining("\n"));
        return (dryRun ? "[dry run] " : "") + matchedRules() + " of " + results.size() + " rule(s) fired in "
                + String.format("%.3f ms", durationNanos / 1e6) + "\n" + body;
    }
}
