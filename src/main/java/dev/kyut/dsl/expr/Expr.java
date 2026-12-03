package dev.kyut.dsl.expr;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Typed abstract syntax tree of DSL expressions (conditions and action arguments).
 * <p>
 * The tree is produced by the parser and is used by three independent consumers:
 * the safe interpreter ({@link ExpressionEvaluator}), the explanation engine
 * ({@link Explanation}) and the static analyzer ({@code dev.kyut.dsl.analysis}).
 */
public sealed interface Expr {

    /** Canonical textual form, used in diagnostics and explanations. */
    String render();

    record Literal(Object value) implements Expr {
        @Override
        public String render() {
            if (value instanceof String s) {
                return "\"" + s.replace("\"", "\\\"") + "\"";
            }
            return String.valueOf(value);
        }
    }

    record Var(String name) implements Expr {
        public Var {
            Objects.requireNonNull(name, "name cannot be null");
        }

        @Override
        public String render() {
            return "#" + name;
        }
    }

    record Property(Expr target, String name) implements Expr {
        @Override
        public String render() {
            return target.render() + "." + name;
        }
    }

    record MethodCall(Expr target, String method, List<Expr> args) implements Expr {
        public MethodCall {
            args = List.copyOf(args);
        }

        @Override
        public String render() {
            return target.render() + "." + method + "("
                    + args.stream().map(Expr::render).collect(Collectors.joining(", ")) + ")";
        }
    }

    enum UnaryOp { NOT, NEG }

    record Unary(UnaryOp op, Expr operand) implements Expr {
        @Override
        public String render() {
            return op == UnaryOp.NOT ? "not " + wrap(operand) : "-" + wrap(operand);
        }
    }

    enum BinaryOp {
        AND("and"), OR("or"),
        EQ("=="), NEQ("!="), GT(">"), GE(">="), LT("<"), LE("<="),
        ADD("+"), SUB("-"), MUL("*"), DIV("/"), MOD("%");

        private final String symbol;

        BinaryOp(String symbol) {
            this.symbol = symbol;
        }

        public String symbol() {
            return symbol;
        }

        public boolean isComparison() {
            return this == EQ || this == NEQ || this == GT || this == GE || this == LT || this == LE;
        }

        public boolean isArithmetic() {
            return this == ADD || this == SUB || this == MUL || this == DIV || this == MOD;
        }

        public boolean isLogical() {
            return this == AND || this == OR;
        }

        /** a op b  <=>  b flip(op) a */
        public BinaryOp flip() {
            return switch (this) {
                case GT -> LT;
                case GE -> LE;
                case LT -> GT;
                case LE -> GE;
                default -> this;
            };
        }

        /** not (a op b)  <=>  a negate(op) b */
        public BinaryOp negate() {
            return switch (this) {
                case EQ -> NEQ;
                case NEQ -> EQ;
                case GT -> LE;
                case GE -> LT;
                case LT -> GE;
                case LE -> GT;
                default -> throw new IllegalStateException("Operator " + this + " has no negation");
            };
        }
    }

    record Binary(BinaryOp op, Expr left, Expr right) implements Expr {
        @Override
        public String render() {
            return wrap(left) + " " + op.symbol() + " " + wrap(right);
        }
    }

    record In(Expr value, List<Expr> options, boolean negated) implements Expr {
        public In {
            options = List.copyOf(options);
        }

        @Override
        public String render() {
            return wrap(value) + (negated ? " not in [" : " in [")
                    + options.stream().map(Expr::render).collect(Collectors.joining(", ")) + "]";
        }
    }

    private static String wrap(Expr e) {
        return (e instanceof Binary || e instanceof In) ? "(" + e.render() + ")" : e.render();
    }

    static Expr literal(Object value) {
        return new Literal(value);
    }

    static Expr var(String name) {
        return new Var(name);
    }
}
