package dev.kyut.dsl.parser;

import dev.kyut.dsl.analysis.Diagnostic;
import dev.kyut.dsl.analysis.Severity;
import dev.kyut.dsl.antlr.BusinessLogicDslLexer;
import dev.kyut.dsl.antlr.BusinessLogicDslParser;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.ast.SourcePosition;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses DSL text into an AST. Unlike the default ANTLR behaviour (print to stderr and silently
 * recover), every lexical and syntax error is collected with its position and reported as a
 * {@link DslSyntaxException}, so a broken rule file can never be activated partially.
 */
public class AntlrRuleSetParser implements RuleSetParser {
    @Override
    public RuleSetNode parse(String source) {
        CollectingErrorListener errors = new CollectingErrorListener();

        BusinessLogicDslLexer lexer = new BusinessLogicDslLexer(CharStreams.fromString(source));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);

        BusinessLogicDslParser parser = new BusinessLogicDslParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);

        BusinessLogicDslParser.RuleSetContext tree = parser.ruleSet();
        if (!errors.diagnostics.isEmpty()) {
            throw new DslSyntaxException(errors.diagnostics);
        }
        return new RuleSetAstBuilder().build(tree);
    }

    private static final class CollectingErrorListener extends BaseErrorListener {
        private final List<Diagnostic> diagnostics = new ArrayList<>();

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                                int charPositionInLine, String msg, RecognitionException e) {
            diagnostics.add(Diagnostic.of(Severity.ERROR, "SYNTAX", null,
                    new SourcePosition(line, charPositionInLine), msg));
        }
    }
}
