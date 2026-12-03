package dev.kyut.dsl.engine;

/** Raised in {@link ExecutionOptions.FailurePolicy#FAIL_FAST} mode when a rule fails. */
public class RuleExecutionException extends RuntimeException {
    private final String ruleName;

    public RuleExecutionException(String ruleName, Throwable cause) {
        super("Rule '%s' failed: %s".formatted(ruleName, cause.getMessage()), cause);
        this.ruleName = ruleName;
    }

    public String ruleName() {
        return ruleName;
    }
}
