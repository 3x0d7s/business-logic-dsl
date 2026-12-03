package dev.kyut.dsl.engine.step;

import dev.kyut.dsl.engine.RuleExecutionChain;
import dev.kyut.dsl.engine.RuleExecutionRequest;
import dev.kyut.dsl.engine.RuleExecutionResult;
import dev.kyut.dsl.engine.RuleExecutionStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Converts an exception thrown by a condition or an action into a {@code FAILED} result,
 * so one broken rule cannot prevent the other rules from running.
 */
public class ErrorIsolationStep implements RuleExecutionStep {
    private static final Logger log = LoggerFactory.getLogger(ErrorIsolationStep.class);

    @Override
    public RuleExecutionResult handle(RuleExecutionRequest request, RuleExecutionChain chain) {
        try {
            return chain.next(request);
        } catch (RuntimeException e) {
            log.warn("Rule '{}' failed: {}", request.rule().name(), e.getMessage());
            return RuleExecutionResult.failed(request.rule().name(), false, rootMessage(e));
        }
    }

    private static String rootMessage(Throwable e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }
}
