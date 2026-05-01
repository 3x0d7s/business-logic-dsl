package dev.kyut.dsl.engine.step;

import dev.kyut.dsl.engine.RuleExecutionChain;
import dev.kyut.dsl.engine.RuleExecutionRequest;
import dev.kyut.dsl.engine.RuleExecutionResult;
import dev.kyut.dsl.engine.RuleExecutionStep;

import java.util.Objects;

public class ContextValidationStep implements RuleExecutionStep {
    @Override
    public RuleExecutionResult handle(RuleExecutionRequest request, RuleExecutionChain chain) {
        Objects.requireNonNull(request.rule(), "rule cannot be null");
        Objects.requireNonNull(request.context(), "context cannot be null");
        return chain.next(request);
    }
}
