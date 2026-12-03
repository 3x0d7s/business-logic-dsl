package dev.kyut.dsl.analysis;

import dev.kyut.dsl.ast.SourcePosition;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.Expr.Binary;
import dev.kyut.dsl.expr.Expr.BinaryOp;
import dev.kyut.dsl.expr.MethodWhitelist;
import dev.kyut.dsl.expr.ValueType;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Static type inference for DSL expressions. With a declared {@code context} schema the checker reports
 * unknown variables and type mismatches; without a schema variables are of type {@code any} and only
 * structural errors (forbidden methods, literal type clashes, non-boolean conditions) are reported.
 */
final class TypeChecker {
    private final Map<String, ValueType> schema;
    private final boolean schemaDeclared;
    private final List<Diagnostic> out;
    private final Set<String> usedVariables;
    private String ruleName;
    private SourcePosition position;

    TypeChecker(Map<String, ValueType> schema, boolean schemaDeclared, List<Diagnostic> out, Set<String> usedVariables) {
        this.schema = schema;
        this.schemaDeclared = schemaDeclared;
        this.out = out;
        this.usedVariables = usedVariables;
    }

    void checkCondition(String rule, SourcePosition pos, Expr condition) {
        this.ruleName = rule;
        this.position = pos;
        ValueType t = infer(condition);
        if (t != ValueType.BOOLEAN && t != ValueType.ANY) {
            error("CONDITION_NOT_BOOLEAN", "condition '%s' has type %s, expected boolean"
                    .formatted(condition.render(), t.display()));
        }
    }

    ValueType checkValue(String rule, SourcePosition pos, Expr value) {
        this.ruleName = rule;
        this.position = pos;
        return infer(value);
    }

    private ValueType infer(Expr e) {
        if (e instanceof Expr.Literal l) {
            return ValueType.of(l.value());
        }
        if (e instanceof Expr.Var v) {
            return variable(v.name());
        }
        if (e instanceof Expr.Property p) {
            ValueType target = infer(p.target());
            if (target == ValueType.NUMBER || target == ValueType.STRING || target == ValueType.BOOLEAN) {
                error("INVALID_PROPERTY", "'%s' is %s and has no property '%s'"
                        .formatted(p.target().render(), target.display(), p.name()));
            }
            return ValueType.ANY;
        }
        if (e instanceof Expr.MethodCall m) {
            ValueType target = infer(m.target());
            m.args().forEach(this::infer);
            MethodWhitelist.Signature sig = MethodWhitelist.lookup(target, m.method());
            if (sig == null) {
                error("METHOD_NOT_ALLOWED", "method '%s' is not allowed on %s (allowed: %s)"
                        .formatted(m.method(), target.display(),
                                target == ValueType.ANY ? "see MethodWhitelist" : MethodWhitelist.describe(target)));
                return ValueType.ANY;
            }
            if (!sig.arities().contains(m.args().size())) {
                error("METHOD_ARITY", "method '%s' does not take %d argument(s)".formatted(m.method(), m.args().size()));
            }
            return sig.resultType();
        }
        if (e instanceof Expr.Unary u) {
            ValueType t = infer(u.operand());
            if (u.op() == Expr.UnaryOp.NOT) {
                expect(u.operand(), t, ValueType.BOOLEAN);
                return ValueType.BOOLEAN;
            }
            expect(u.operand(), t, ValueType.NUMBER);
            return ValueType.NUMBER;
        }
        if (e instanceof Expr.In in) {
            ValueType t = infer(in.value());
            for (Expr option : in.options()) {
                ValueType o = infer(option);
                if (!t.comparableWith(o)) {
                    error("TYPE_MISMATCH", "'%s' (%s) is compared with %s (%s): the check is always false"
                            .formatted(in.value().render(), t.display(), option.render(), o.display()));
                }
            }
            return ValueType.BOOLEAN;
        }
        return binary((Binary) e);
    }

    private ValueType binary(Binary b) {
        ValueType l = infer(b.left());
        ValueType r = infer(b.right());
        BinaryOp op = b.op();
        if (op.isLogical()) {
            expect(b.left(), l, ValueType.BOOLEAN);
            expect(b.right(), r, ValueType.BOOLEAN);
            return ValueType.BOOLEAN;
        }
        if (op == BinaryOp.EQ || op == BinaryOp.NEQ) {
            if (!l.comparableWith(r)) {
                error("TYPE_MISMATCH", "'%s' compares %s with %s: the result is always %s"
                        .formatted(b.render(), l.display(), r.display(), op == BinaryOp.EQ ? "false" : "true"));
            }
            return ValueType.BOOLEAN;
        }
        if (op.isComparison()) {
            boolean ok = (l == ValueType.ANY || r == ValueType.ANY)
                    || (l == r && (l == ValueType.NUMBER || l == ValueType.STRING));
            if (!ok) {
                error("TYPE_MISMATCH", "'%s' cannot order %s and %s".formatted(b.render(), l.display(), r.display()));
            }
            return ValueType.BOOLEAN;
        }
        if (op == BinaryOp.ADD && (l == ValueType.STRING || r == ValueType.STRING)) {
            return ValueType.STRING;
        }
        expect(b.left(), l, ValueType.NUMBER);
        expect(b.right(), r, ValueType.NUMBER);
        return ValueType.NUMBER;
    }

    private ValueType variable(String name) {
        usedVariables.add(name);
        ValueType t = schema.get(name);
        if (t != null) {
            return t;
        }
        if (schemaDeclared) {
            String hint = closest(name, schema.keySet());
            error("UNKNOWN_VARIABLE", "variable '#%s' is not declared in context%s"
                    .formatted(name, hint == null ? "" : " (did you mean '#" + hint + "'?)"));
        }
        return ValueType.ANY;
    }

    private void expect(Expr e, ValueType actual, ValueType expected) {
        if (actual != expected && actual != ValueType.ANY && actual != ValueType.NULL) {
            error("TYPE_MISMATCH", "'%s' has type %s, expected %s".formatted(e.render(), actual.display(), expected.display()));
        }
    }

    private void error(String code, String message) {
        out.add(Diagnostic.of(Severity.ERROR, code, ruleName, position, message));
    }

    static String closest(String name, Set<String> candidates) {
        return candidates.stream()
                .min(Comparator.comparingInt(c -> levenshtein(name.toLowerCase(), c.toLowerCase())))
                .filter(c -> levenshtein(name.toLowerCase(), c.toLowerCase()) <= Math.max(2, name.length() / 3))
                .orElse(null);
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
