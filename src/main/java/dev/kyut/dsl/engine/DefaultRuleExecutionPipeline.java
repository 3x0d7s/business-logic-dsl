package dev.kyut.dsl.engine;

import dev.kyut.dsl.engine.step.ActionExecutionStep;
import dev.kyut.dsl.engine.step.ConditionEvaluationStep;
import dev.kyut.dsl.engine.step.ContextValidationStep;

import java.util.ArrayList;
import java.util.List;

/** Chain of responsibility executed for every rule. Error isolation is added by {@link RuleEngine}. */
public class DefaultRuleExecutionPipeline {
    private final List<RuleExecutionStep> steps;

    public DefaultRuleExecutionPipeline() {
        this(List.of(
                new ContextValidationStep(),
                new ConditionEvaluationStep(),
                new ActionExecutionStep()
        ));
    }

    public DefaultRuleExecutionPipeline(List<RuleExecutionStep> steps) {
        this.steps = List.copyOf(steps);
    }

    public List<RuleExecutionStep> steps() {
        return steps;
    }

    public RuleExecutionResult execute(RuleExecutionRequest request) {
        return new InternalChain(steps).next(request);
    }

    private static final class InternalChain implements RuleExecutionChain {
        private final List<RuleExecutionStep> steps;
        private int index = 0;

        private InternalChain(List<RuleExecutionStep> steps) {
            this.steps = new ArrayList<>(steps);
        }

        @Override
        public RuleExecutionResult next(RuleExecutionRequest request) {
            if (index >= steps.size()) {
                return RuleExecutionResult.skipped(request.rule().name());
            }
            RuleExecutionStep current = steps.get(index++);
            return current.handle(request, this);
        }
    }
}
