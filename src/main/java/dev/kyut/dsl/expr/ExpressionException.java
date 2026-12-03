package dev.kyut.dsl.expr;

/** Runtime error while evaluating a DSL expression. */
public class ExpressionException extends RuntimeException {
    public ExpressionException(String message) {
        super(message);
    }

    public ExpressionException(String message, Throwable cause) {
        super(message, cause);
    }
}
