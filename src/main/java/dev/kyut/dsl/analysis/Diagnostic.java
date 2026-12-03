package dev.kyut.dsl.analysis;

import dev.kyut.dsl.ast.SourcePosition;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * A single finding of the parser or the static analyzer.
 *
 * @param code     stable machine-readable identifier, e.g. {@code DEAD_RULE}
 * @param ruleName rule the finding refers to, or {@code null}
 * @param witness  optional concrete context that demonstrates the problem (counter-example)
 */
public record Diagnostic(
        Severity severity,
        String code,
        String message,
        String ruleName,
        SourcePosition position,
        Map<String, Object> witness
) {
    public Diagnostic {
        position = position == null ? SourcePosition.UNKNOWN : position;
        witness = witness == null ? Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(witness));
    }

    public static Diagnostic of(Severity severity, String code, String ruleName, SourcePosition position, String message) {
        return new Diagnostic(severity, code, message, ruleName, position, Map.of());
    }

    public Diagnostic withWitness(Map<String, Object> witness) {
        return new Diagnostic(severity, code, message, ruleName, position, witness);
    }

    public String format() {
        StringBuilder sb = new StringBuilder();
        sb.append(severity).append(' ').append('[').append(code).append(']');
        if (position.line() > 0) {
            sb.append(" at ").append(position);
        }
        if (ruleName != null) {
            sb.append(" rule ").append(ruleName);
        }
        sb.append(": ").append(message);
        if (!witness.isEmpty()) {
            sb.append("\n      example context: ").append(witness.entrySet().stream()
                    .map(e -> e.getKey() + " = " + dev.kyut.dsl.expr.Expr.literal(e.getValue()).render())
                    .collect(Collectors.joining(", ", "{", "}")));
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return format();
    }
}
