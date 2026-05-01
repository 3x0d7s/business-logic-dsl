package dev.kyut.dsl.engine;

public record RuleExecutionResult(
        String ruleName,
        boolean matched,
        int actionsExecuted
) {
    public static RuleExecutionResult skipped(String ruleName) {
        return new RuleExecutionResult(ruleName, false, 0);
    }

    public static RuleExecutionResult executed(String ruleName, int actionsExecuted) {
        return new RuleExecutionResult(ruleName, true, actionsExecuted);
    }
}
