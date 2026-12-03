package dev.kyut.dsl.loader;

import dev.kyut.dsl.analysis.Diagnostic;

import java.util.List;

/**
 * The rule set was rejected (syntax errors, static analysis errors or failing embedded tests).
 * The currently active rule set stays untouched.
 */
public class RuleSetValidationException extends RuntimeException {
    private final List<Diagnostic> diagnostics;

    public RuleSetValidationException(String message) {
        this(message, List.of());
    }

    public RuleSetValidationException(String message, List<Diagnostic> diagnostics) {
        super(message);
        this.diagnostics = List.copyOf(diagnostics);
    }

    public List<Diagnostic> diagnostics() {
        return diagnostics;
    }
}
