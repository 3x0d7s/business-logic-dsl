package dev.kyut.dsl.parser;

import dev.kyut.dsl.antlr.BusinessLogicDslLexer;
import dev.kyut.dsl.antlr.BusinessLogicDslParser;
import dev.kyut.dsl.ast.RuleSetNode;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;

public class AntlrRuleSetParser implements RuleSetParser {
    @Override
    public RuleSetNode parse(String source) {
        BusinessLogicDslLexer lexer = new BusinessLogicDslLexer(CharStreams.fromString(source));
        BusinessLogicDslParser parser = new BusinessLogicDslParser(new CommonTokenStream(lexer));
        return new RuleSetAstBuilder().visitRuleSet(parser.ruleSet());
    }
}
