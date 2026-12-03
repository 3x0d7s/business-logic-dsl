package dev.kyut.dsl.engine.step;

import dev.kyut.dsl.engine.RuleExecutionChain;
import dev.kyut.dsl.engine.RuleExecutionRequest;
import dev.kyut.dsl.engine.RuleExecutionResult;
import dev.kyut.dsl.engine.RuleExecutionStep;
import dev.kyut.dsl.expr.Explanation;

public class ConditionEvaluationStep implements RuleExecutionStep {
    @Override
    public RuleExecutionResult handle(RuleExecutionRequest request, RuleExecutionChain chain) {
        Explanation explanation = request.explain() ? request.rule().condition().explain(request.context()) : null;
        boolean matched = explanation != null
                ? explanation.isTrue()
                : request.rule().condition().evaluate(request.context());
        if (explanation != null && explanation.status() == Explanation.Status.ERROR) {
            return RuleExecutionResult.failed(request.rule().name(), false, explanation.detail())
                    .withExplanation(explanation);
        }
        RuleExecutionResult result = matched
                ? chain.next(request)
                : RuleExecutionResult.skipped(request.rule().name());
        return explanation == null ? result : result.withExplanation(explanation);
    }
}
