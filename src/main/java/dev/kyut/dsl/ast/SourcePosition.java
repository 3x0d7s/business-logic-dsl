package dev.kyut.dsl.ast;

/**
 * Position of a construct in the DSL source (1-based line, 0-based column, as reported by ANTLR).
 */
public record SourcePosition(int line, int column) {
    public static final SourcePosition UNKNOWN = new SourcePosition(0, 0);

    @Override
    public String toString() {
        return line + ":" + column;
    }
}
