package dev.kyut.dsl.parser;

import dev.kyut.dsl.analysis.Diagnostic;
import dev.kyut.dsl.loader.RuleSetValidationException;

import java.util.List;
import java.util.stream.Collectors;

/** Thrown when DSL text is syntactically invalid. Contains every syntax error with its position. */
public class DslSyntaxException extends RuleSetValidationException {
    public DslSyntaxException(List<Diagnostic> diagnostics) {
        super("DSL syntax error(s):\n" + diagnostics.stream().map(Diagnostic::format).collect(Collectors.joining("\n")),
                diagnostics);
    }
}
