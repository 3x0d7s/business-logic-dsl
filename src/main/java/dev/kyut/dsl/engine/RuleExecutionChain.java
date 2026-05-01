package dev.kyut.dsl.engine;

public interface RuleExecutionChain {
    RuleExecutionResult next(RuleExecutionRequest request);
}
