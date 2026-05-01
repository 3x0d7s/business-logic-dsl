package dev.kyut.dsl.core;

@FunctionalInterface
public interface Action {
    void execute(RuleContext context);
}
