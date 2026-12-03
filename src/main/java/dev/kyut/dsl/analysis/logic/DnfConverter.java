package dev.kyut.dsl.analysis.logic;

import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.Expr.Binary;
import dev.kyut.dsl.expr.Expr.BinaryOp;
import dev.kyut.dsl.expr.Expr.In;
import dev.kyut.dsl.expr.Expr.Literal;
import dev.kyut.dsl.expr.Expr.Property;
import dev.kyut.dsl.expr.Expr.Unary;
import dev.kyut.dsl.expr.Expr.Var;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Abstract interpretation of a condition: converts it to disjunctive normal form over {@link Box}es.
 * <p>
 * Soundness: the union of the produced boxes is a superset of the set of contexts in which the condition
 * is true (over-approximation). Atoms that cannot be interpreted precisely become opaque symbols; if the
 * DNF would exceed {@link #MAX_BOXES}, the result degrades to {@code TOP} and is marked inexact. Checks that
 * need under-approximation (rule shadowing) use the result only when {@link Dnf#exact()} is true.
 */
public final class DnfConverter {
    public static final int MAX_BOXES = 256;

    /** DNF of a condition. {@code exact} = no information was lost by size limits. */
    public record Dnf(List<Box> boxes, boolean exact) {
        public boolean isUnsatisfiable() {
            return boxes.stream().allMatch(Box::isEmpty);
        }

        public List<Box> satisfiable() {
            return boxes.stream().filter(b -> !b.isEmpty()).toList();
        }
    }

    private boolean exact;

    public Dnf convert(Expr condition) {
        exact = true;
        List<Box> boxes = dnf(condition, false);
        return new Dnf(boxes, exact);
    }

    private List<Box> dnf(Expr e, boolean negated) {
        if (e instanceof Binary b && b.op().isLogical()) {
            boolean conjunction = (b.op() == BinaryOp.AND) != negated; // De Morgan
            List<Box> left = dnf(b.left(), negated);
            List<Box> right = dnf(b.right(), negated);
            return conjunction ? product(left, right) : union(left, right);
        }
        if (e instanceof Unary u && u.op() == Expr.UnaryOp.NOT) {
            return dnf(u.operand(), !negated);
        }
        return atom(e, negated);
    }

    private List<Box> product(List<Box> a, List<Box> b) {
        if ((long) a.size() * b.size() > MAX_BOXES) {
            exact = false;
            return List.of(Box.TOP);
        }
        List<Box> out = new ArrayList<>();
        for (Box x : a) {
            for (Box y : b) {
                Box z = x.intersect(y);
                if (!z.isEmpty()) out.add(z);
            }
        }
        return out.isEmpty() ? List.of(Box.bottom()) : out;
    }

    private List<Box> union(List<Box> a, List<Box> b) {
        if (a.size() + b.size() > MAX_BOXES) {
            exact = false;
            return List.of(Box.TOP);
        }
        List<Box> out = new ArrayList<>();
        a.stream().filter(x -> !x.isEmpty()).forEach(out::add);
        b.stream().filter(x -> !x.isEmpty()).forEach(out::add);
        return out.isEmpty() ? List.of(Box.bottom()) : out;
    }

    // ------------------------------------------------------------------ atoms

    private List<Box> atom(Expr e, boolean negated) {
        // constant
        if (e instanceof Literal l) {
            boolean truth = Boolean.TRUE.equals(l.value());
            return List.of(truth != negated ? Box.TOP : Box.bottom());
        }
        // boolean variable used as condition: #vip  <=>  #vip == true
        Optional<String> path = pathOf(e);
        if (path.isPresent()) {
            return List.of(Box.of(path.get(), negated
                    ? VarConstraint.noneOf(Set.of(Boolean.TRUE))
                    : VarConstraint.oneOf(Set.of(Boolean.TRUE))));
        }
        if (e instanceof In in) {
            Optional<String> p = pathOf(in.value());
            Optional<Set<Object>> values = literals(in.options());
            if (p.isPresent() && values.isPresent()) {
                boolean member = in.negated() == negated;
                return List.of(Box.of(p.get(), member ? VarConstraint.oneOf(values.get()) : VarConstraint.noneOf(values.get())));
            }
        }
        if (e instanceof Binary b && b.op().isComparison()) {
            List<Box> result = comparison(b, negated);
            if (result != null) return result;
        }
        String key = e.render();
        return List.of(Box.opaque(key, !negated));
    }

    private List<Box> comparison(Binary b, boolean negated) {
        BinaryOp op = b.op();
        Optional<String> leftPath = pathOf(b.left());
        Optional<String> rightPath = pathOf(b.right());
        String path;
        Object value;
        if (leftPath.isPresent() && b.right() instanceof Literal l) {
            path = leftPath.get();
            value = l.value();
        } else if (rightPath.isPresent() && b.left() instanceof Literal l) {
            path = rightPath.get();
            value = l.value();
            op = op.flip();
        } else if (b.left() instanceof Literal x && b.right() instanceof Literal y) {
            boolean truth = dev.kyut.dsl.expr.ExpressionEvaluator.test(b, java.util.Map.of());
            return List.of(truth != negated ? Box.TOP : Box.bottom());
        } else {
            return null;
        }

        if (op == BinaryOp.EQ || op == BinaryOp.NEQ) {
            boolean equal = (op == BinaryOp.EQ) != negated;
            if (value == null) {
                return List.of(Box.of(path, equal ? VarConstraint.isNull() : VarConstraint.notNull()));
            }
            return List.of(Box.of(path, equal ? VarConstraint.oneOf(Set.of(value)) : VarConstraint.noneOf(Set.of(value))));
        }
        if (!(value instanceof Number n)) {
            return null; // ordering on strings: keep opaque
        }
        BigDecimal v = dev.kyut.dsl.expr.ExpressionEvaluator.toDecimal(n);
        if (!negated) {
            return List.of(Box.of(path, VarConstraint.interval(interval(op, v))));
        }
        // not (x > v)  <=>  x <= v  or  x is null   (ordering comparisons with null are false)
        return List.of(
                Box.of(path, VarConstraint.interval(interval(op.negate(), v))),
                Box.of(path, VarConstraint.isNull()));
    }

    private static Interval interval(BinaryOp op, BigDecimal v) {
        return switch (op) {
            case GT -> Interval.greaterThan(v, false);
            case GE -> Interval.greaterThan(v, true);
            case LT -> Interval.lessThan(v, false);
            case LE -> Interval.lessThan(v, true);
            default -> throw new IllegalArgumentException(op.name());
        };
    }

    /** {@code #a} → "a", {@code #a.b.c} → "a.b.c"; anything else is not a variable path. */
    public static Optional<String> pathOf(Expr e) {
        if (e instanceof Var v) return Optional.of(v.name());
        if (e instanceof Property p) return pathOf(p.target()).map(base -> base + "." + p.name());
        return Optional.empty();
    }

    private static Optional<Set<Object>> literals(List<Expr> options) {
        Set<Object> values = new HashSet<>();
        for (Expr o : options) {
            if (!(o instanceof Literal l)) return Optional.empty();
            values.add(l.value());
        }
        return Optional.of(values);
    }
}
