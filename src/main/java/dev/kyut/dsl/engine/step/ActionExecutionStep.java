package dev.kyut.dsl.engine.step;

import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.engine.RuleExecutionChain;
import dev.kyut.dsl.engine.RuleExecutionRequest;
import dev.kyut.dsl.engine.RuleExecutionResult;
import dev.kyut.dsl.engine.RuleExecutionStep;

public class ActionExecutionStep implements RuleExecutionStep {
    @Override
    public RuleExecutionResult handle(RuleExecutionRequest request, RuleExecutionChain chain) {
        int executed = 0;
        for (Action action : request.rule().actions()) {
            // in a dry run only context-local decisions (set #x = ...) are applied
            if (request.dryRun() && !(action instanceof dev.kyut.dsl.action.PureAction)) {
                continue;
            }
            action.execute(request.context());
            executed++;
        }
        return RuleExecutionResult.executed(request.rule().name(), executed);
    }
}
