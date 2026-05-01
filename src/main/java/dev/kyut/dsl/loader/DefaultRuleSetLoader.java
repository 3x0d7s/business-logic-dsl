package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.parser.RuleSetParser;

import java.util.Objects;

public class DefaultRuleSetLoader implements RuleSetLoader {
    private final RuleSetParser parser;
    private final RuleSetCompiler compiler;

    public DefaultRuleSetLoader(RuleSetParser parser, RuleSetCompiler compiler) {
        this.parser = Objects.requireNonNull(parser, "parser cannot be null");
        this.compiler = Objects.requireNonNull(compiler, "compiler cannot be null");
    }

    @Override
    public RuleSet load(String source) {
        return compiler.compile(parser.parse(source));
    }
}
