package dev.kyut.dsl.expr;

import java.util.List;

/**
 * Evaluation trace of a condition: the value of every logical sub-expression, so that a business user
 * can see <i>why</i> a rule fired or did not fire.
 */
public record Explanation(String expression, Object value, Status status, String detail, List<Explanation> children) {

    public enum Status { TRUE, FALSE, VALUE, NOT_EVALUATED, ERROR }

    public Explanation {
        children = List.copyOf(children);
    }

    static Explanation node(String expression, Object value, String detail, List<Explanation> children) {
        Status status = value instanceof Boolean b ? (b ? Status.TRUE : Status.FALSE) : Status.VALUE;
        return new Explanation(expression, value, status, detail, children);
    }

    static Explanation notEvaluated(String expression) {
        return new Explanation(expression, null, Status.NOT_EVALUATED, "not evaluated (short-circuit)", List.of());
    }

    static Explanation error(String expression, String message) {
        return new Explanation(expression, null, Status.ERROR, message, List.of());
    }

    public boolean isTrue() {
        return status == Status.TRUE;
    }

    /** Multi-line tree rendering, e.g. {@code [-] #tier == "VIP"   ("GOLD" == "VIP")}. */
    public String render() {
        StringBuilder sb = new StringBuilder();
        render(sb, 0);
        return sb.toString().stripTrailing();
    }

    private void render(StringBuilder sb, int depth) {
        sb.append("  ".repeat(depth)).append(marker()).append(' ').append(expression);
        if (detail != null) {
            sb.append("   (").append(detail).append(')');
        }
        sb.append('\n');
        for (Explanation child : children) {
            child.render(sb, depth + 1);
        }
    }

    private String marker() {
        return switch (status) {
            case TRUE -> "[+]";
            case FALSE -> "[-]";
            case VALUE -> "[=]";
            case NOT_EVALUATED -> "[ ]";
            case ERROR -> "[!]";
        };
    }
}
