package dev.kyut.dsl.parser;

import dev.kyut.dsl.ast.RuleSetNode;

public interface RuleSetParser {
    RuleSetNode parse(String source);
}
