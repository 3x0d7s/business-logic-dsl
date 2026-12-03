package dev.kyut.dsl.engine;

/**
 * Engine options.
 *
 * @param strategy      {@link Strategy#ALL_MATCHES}: every matching rule fires (respecting {@code stop});
 *                      {@link Strategy#FIRST_MATCH}: only the highest-priority matching rule fires
 * @param failurePolicy {@link FailurePolicy#ISOLATE}: a failing rule is reported and the others still run;
 *                      {@link FailurePolicy#FAIL_FAST}: the first failure aborts execution
 */
public record ExecutionOptions(Strategy strategy, FailurePolicy failurePolicy, boolean dryRun, boolean explain) {

    public enum Strategy { ALL_MATCHES, FIRST_MATCH }

    /**
     * ISOLATE: report the failure and continue; FAIL_FAST: stop and throw {@link RuleExecutionException};
     * PROPAGATE: stop and rethrow the original exception (guard rules that reject an operation by throwing
     * a domain exception, e.g. {@code BusinessRuleException}).
     */
    public enum FailurePolicy { ISOLATE, FAIL_FAST, PROPAGATE }

    public static ExecutionOptions defaults() {
        return new ExecutionOptions(Strategy.ALL_MATCHES, FailurePolicy.ISOLATE, false, false);
    }

    /** Guard mode: the first exception thrown by a condition or an action is rethrown unchanged. */
    public static ExecutionOptions guard() {
        return new ExecutionOptions(Strategy.ALL_MATCHES, FailurePolicy.PROPAGATE, false, false);
    }

    public static ExecutionOptions simulation() {
        return new ExecutionOptions(Strategy.ALL_MATCHES, FailurePolicy.ISOLATE, true, true);
    }

    public ExecutionOptions withStrategy(Strategy value) {
        return new ExecutionOptions(value, failurePolicy, dryRun, explain);
    }

    public ExecutionOptions withFailurePolicy(FailurePolicy value) {
        return new ExecutionOptions(strategy, value, dryRun, explain);
    }

    public ExecutionOptions withExplain(boolean value) {
        return new ExecutionOptions(strategy, failurePolicy, dryRun, value);
    }

    public ExecutionOptions withDryRun(boolean value) {
        return new ExecutionOptions(strategy, failurePolicy, value, explain);
    }
}
