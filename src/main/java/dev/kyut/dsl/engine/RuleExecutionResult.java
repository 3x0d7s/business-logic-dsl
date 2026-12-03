package dev.kyut.dsl.engine;

import dev.kyut.dsl.expr.Explanation;

/**
 * Outcome of one rule for one context.
 *
 * @param matched        the condition was true
 * @param explanation    evaluation trace (only when requested and the condition supports it)
 * @param error          error message for {@link Status#FAILED}
 * @param durationNanos  time spent on this rule
 */
public record RuleExecutionResult(
        String ruleName,
        boolean matched,
        int actionsExecuted,
        Status status,
        Explanation explanation,
        String error,
        long durationNanos
) {
    public enum Status {
        /** condition true, actions executed (or would be executed in dry-run mode) */
        FIRED,
        /** condition false */
        NOT_MATCHED,
        /** condition or an action threw an exception */
        FAILED,
        /** not evaluated because a higher-priority rule stopped evaluation */
        SKIPPED
    }

    public RuleExecutionResult(String ruleName, boolean matched, int actionsExecuted) {
        this(ruleName, matched, actionsExecuted, matched ? Status.FIRED : Status.NOT_MATCHED, null, null, 0);
    }

    public static RuleExecutionResult skipped(String ruleName) {
        return new RuleExecutionResult(ruleName, false, 0);
    }

    public static RuleExecutionResult executed(String ruleName, int actionsExecuted) {
        return new RuleExecutionResult(ruleName, true, actionsExecuted);
    }

    public static RuleExecutionResult failed(String ruleName, boolean matched, String error) {
        return new RuleExecutionResult(ruleName, matched, 0, Status.FAILED, null, error, 0);
    }

    public static RuleExecutionResult stopped(String ruleName, String byRule) {
        return new RuleExecutionResult(ruleName, false, 0, Status.SKIPPED, null, "stopped by rule " + byRule, 0);
    }

    public boolean fired() {
        return status == Status.FIRED;
    }

    public RuleExecutionResult withExplanation(Explanation value) {
        return new RuleExecutionResult(ruleName, matched, actionsExecuted, status, value, error, durationNanos);
    }

    public RuleExecutionResult withDuration(long nanos) {
        return new RuleExecutionResult(ruleName, matched, actionsExecuted, status, explanation, error, nanos);
    }
}
