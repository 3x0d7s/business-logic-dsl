package dev.kyut.dsl.core;

@FunctionalInterface
public interface Condition {
    boolean evaluate(RuleContext context);
}
