package dev.kyut.dsl.engine;

public interface RuleExecutionStep {
    RuleExecutionResult handle(RuleExecutionRequest request, RuleExecutionChain chain);
}
