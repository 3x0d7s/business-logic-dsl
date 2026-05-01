package dev.kyut.dsl.engine.step;

import dev.kyut.dsl.engine.RuleExecutionChain;
import dev.kyut.dsl.engine.RuleExecutionRequest;
import dev.kyut.dsl.engine.RuleExecutionResult;
import dev.kyut.dsl.engine.RuleExecutionStep;

public class ConditionEvaluationStep implements RuleExecutionStep {
    @Override
    public RuleExecutionResult handle(RuleExecutionRequest request, RuleExecutionChain chain) {
        boolean matched = request.rule().condition().evaluate(request.context());
        if (!matched) {
            return RuleExecutionResult.skipped(request.rule().name());
        }
        return chain.next(request);
    }
}
