package dev.kyut.dsl.expr;

import dev.kyut.dsl.expr.Expr.Binary;
import dev.kyut.dsl.expr.Expr.BinaryOp;
import dev.kyut.dsl.expr.Expr.In;
import dev.kyut.dsl.expr.Expr.Literal;
import dev.kyut.dsl.expr.Expr.MethodCall;
import dev.kyut.dsl.expr.Expr.Property;
import dev.kyut.dsl.expr.Expr.Unary;
import dev.kyut.dsl.expr.Expr.Var;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Sandboxed interpreter of DSL expressions.
 * <p>
 * Unlike evaluating raw SpEL with {@code StandardEvaluationContext}, this interpreter cannot reach
 * arbitrary Java types, constructors or static methods: only context variables, read-only
 * properties (map keys, record components, getters) and an explicit whitelist of
 * side-effect-free methods ({@link MethodWhitelist}) are available. Semantics are null-safe:
 * navigation through {@code null} yields {@code null}, and ordering comparisons with {@code null}
 * are {@code false}.
 */
public final class ExpressionEvaluator {
    private static final MathContext MATH = MathContext.DECIMAL64;

    private ExpressionEvaluator() {
    }

    // ------------------------------------------------------------------ public API

    public static Object evaluate(Expr expr, Map<String, Object> vars) {
        return eval(expr, vars);
    }

    /** Evaluates a condition. {@code null} is treated as {@code false}. */
    public static boolean test(Expr expr, Map<String, Object> vars) {
        return truthy(eval(expr, vars), expr);
    }

    /** Evaluates a condition and records the value of every logical sub-expression. */
    public static Explanation explain(Expr expr, Map<String, Object> vars) {
        try {
            return explainNode(expr, vars);
        } catch (RuntimeException e) {
            return Explanation.error(expr.render(), e.getMessage());
        }
    }

    // ------------------------------------------------------------------ evaluation

    private static Object eval(Expr expr, Map<String, Object> vars) {
        if (expr instanceof Literal l) {
            return l.value();
        }
        if (expr instanceof Var v) {
            return vars.get(v.name());
        }
        if (expr instanceof Property p) {
            return property(eval(p.target(), vars), p.name());
        }
        if (expr instanceof MethodCall m) {
            return invoke(m, eval(m.target(), vars), evalAll(m.args(), vars));
        }
        if (expr instanceof Unary u) {
            return u.op() == Expr.UnaryOp.NOT
                    ? !truthy(eval(u.operand(), vars), u.operand())
                    : negate(eval(u.operand(), vars));
        }
        if (expr instanceof Binary b) {
            return binary(b, vars);
        }
        In in = (In) expr;
        Object value = eval(in.value(), vars);
        boolean found = false;
        for (Expr option : in.options()) {
            if (valuesEqual(value, eval(option, vars))) {
                found = true;
                break;
            }
        }
        return in.negated() != found;
    }

    private static Object binary(Binary b, Map<String, Object> vars) {
        BinaryOp op = b.op();
        if (op == BinaryOp.AND) {
            return truthy(eval(b.left(), vars), b.left()) && truthy(eval(b.right(), vars), b.right());
        }
        if (op == BinaryOp.OR) {
            return truthy(eval(b.left(), vars), b.left()) || truthy(eval(b.right(), vars), b.right());
        }
        Object left = eval(b.left(), vars);
        Object right = eval(b.right(), vars);
        if (op.isComparison()) {
            return compare(op, left, right);
        }
        return arithmetic(op, left, right);
    }

    private static List<Object> evalAll(List<Expr> exprs, Map<String, Object> vars) {
        List<Object> values = new ArrayList<>(exprs.size());
        for (Expr e : exprs) {
            values.add(eval(e, vars));
        }
        return values;
    }

    // ------------------------------------------------------------------ explanation

    private static Explanation explainNode(Expr expr, Map<String, Object> vars) {
        if (expr instanceof Binary b && b.op().isLogical()) {
            Explanation left = explainNode(b.left(), vars);
            boolean leftTrue = Boolean.TRUE.equals(left.value());
            boolean shortCircuit = (b.op() == BinaryOp.AND) != leftTrue;
            Explanation right = shortCircuit
                    ? Explanation.notEvaluated(b.right().render())
                    : explainNode(b.right(), vars);
            boolean value = b.op() == BinaryOp.AND
                    ? leftTrue && Boolean.TRUE.equals(right.value())
                    : leftTrue || Boolean.TRUE.equals(right.value());
            return Explanation.node(expr.render(), value, null, List.of(left, right));
        }
        if (expr instanceof Unary u && u.op() == Expr.UnaryOp.NOT) {
            Explanation inner = explainNode(u.operand(), vars);
            return Explanation.node(expr.render(), !Boolean.TRUE.equals(inner.value()), null, List.of(inner));
        }
        if (expr instanceof Binary b && b.op().isComparison()) {
            Object left = eval(b.left(), vars);
            Object right = eval(b.right(), vars);
            String detail = show(left) + " " + b.op().symbol() + " " + show(right);
            return Explanation.node(expr.render(), compare(b.op(), left, right), detail, List.of());
        }
        if (expr instanceof In in) {
            Object value = eval(in.value(), vars);
            Object result = eval(expr, vars);
            return Explanation.node(expr.render(), result, show(value) + (in.negated() ? " not in " : " in ")
                    + in.options().stream().map(o -> show(eval(o, vars))).toList(), List.of());
        }
        Object value = eval(expr, vars);
        return Explanation.node(expr.render(), value, expr instanceof Literal ? null : show(value), List.of());
    }

    static String show(Object value) {
        if (value == null) return "null";
        if (value instanceof CharSequence s) return "\"" + s + "\"";
        if (value instanceof BigDecimal d) return d.stripTrailingZeros().toPlainString();
        return String.valueOf(value);
    }

    // ------------------------------------------------------------------ semantics helpers

    public static boolean truthy(Object value, Expr source) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        throw new ExpressionException("Expression '%s' must be boolean but was %s (%s)"
                .formatted(source.render(), show(value), ValueType.of(value).display()));
    }

    public static boolean valuesEqual(Object a, Object b) {
        if (a == null || b == null) {
            return a == b;
        }
        if (a instanceof Number x && b instanceof Number y) {
            return toDecimal(x).compareTo(toDecimal(y)) == 0;
        }
        if (a instanceof Enum<?> e) a = e.name();
        if (b instanceof Enum<?> e) b = e.name();
        if (a instanceof CharSequence x && b instanceof CharSequence y) {
            return x.toString().equals(y.toString());
        }
        return Objects.equals(a, b);
    }

    private static boolean compare(BinaryOp op, Object left, Object right) {
        if (op == BinaryOp.EQ) return valuesEqual(left, right);
        if (op == BinaryOp.NEQ) return !valuesEqual(left, right);
        if (left == null || right == null) {
            return false;
        }
        int cmp;
        if (left instanceof Number x && right instanceof Number y) {
            cmp = toDecimal(x).compareTo(toDecimal(y));
        } else if (left instanceof CharSequence x && right instanceof CharSequence y) {
            cmp = x.toString().compareTo(y.toString());
        } else {
            throw new ExpressionException("Cannot compare %s with %s using '%s'"
                    .formatted(ValueType.of(left).display(), ValueType.of(right).display(), op.symbol()));
        }
        return switch (op) {
            case GT -> cmp > 0;
            case GE -> cmp >= 0;
            case LT -> cmp < 0;
            case LE -> cmp <= 0;
            default -> throw new IllegalStateException(op.name());
        };
    }

    private static Object arithmetic(BinaryOp op, Object left, Object right) {
        if (op == BinaryOp.ADD && (left instanceof CharSequence || right instanceof CharSequence)) {
            return String.valueOf(left) + right;
        }
        if (left == null || right == null) {
            return null;
        }
        if (!(left instanceof Number x) || !(right instanceof Number y)) {
            throw new ExpressionException("Operator '%s' expects numbers but got %s and %s"
                    .formatted(op.symbol(), ValueType.of(left).display(), ValueType.of(right).display()));
        }
        BigDecimal a = toDecimal(x);
        BigDecimal b = toDecimal(y);
        BigDecimal result = switch (op) {
            case ADD -> a.add(b, MATH);
            case SUB -> a.subtract(b, MATH);
            case MUL -> a.multiply(b, MATH);
            case DIV -> {
                if (b.signum() == 0) throw new ExpressionException("Division by zero");
                yield a.divide(b, MATH);
            }
            case MOD -> {
                if (b.signum() == 0) throw new ExpressionException("Division by zero");
                yield a.remainder(b, MATH);
            }
            default -> throw new IllegalStateException(op.name());
        };
        return normalize(result);
    }

    private static Object negate(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return normalize(toDecimal(n).negate());
        throw new ExpressionException("Unary '-' expects a number but got " + ValueType.of(value).display());
    }

    /** Integral results become {@code Long}, others stay {@code BigDecimal}. */
    public static Object normalize(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            try {
                return stripped.longValueExact();
            } catch (ArithmeticException tooBig) {
                return stripped;
            }
        }
        return stripped;
    }

    public static BigDecimal toDecimal(Number n) {
        if (n instanceof BigDecimal d) return d;
        if (n instanceof BigInteger i) return new BigDecimal(i);
        if (n instanceof Double || n instanceof Float) return new BigDecimal(n.toString());
        return BigDecimal.valueOf(n.longValue());
    }

    // ------------------------------------------------------------------ properties

    static Object property(Object target, String name) {
        if (target == null) {
            return null;
        }
        if (target instanceof Map<?, ?> map) {
            return map.get(name);
        }
        Class<?> type = target.getClass();
        try {
            if (type.isRecord()) {
                for (RecordComponent rc : type.getRecordComponents()) {
                    if (rc.getName().equals(name)) {
                        Method accessor = rc.getAccessor();
                        accessor.trySetAccessible();
                        return accessor.invoke(target);
                    }
                }
            }
            String cap = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            for (String candidate : new String[]{"get" + cap, "is" + cap}) {
                Method m = findPublicNoArg(type, candidate);
                if (m != null) {
                    return m.invoke(target);
                }
            }
            var field = type.getField(name);
            if (Modifier.isPublic(field.getModifiers())) {
                return field.get(target);
            }
        } catch (NoSuchFieldException ignored) {
            // fall through
        } catch (ReflectiveOperationException e) {
            throw new ExpressionException("Cannot read property '%s' of %s".formatted(name, type.getSimpleName()), e);
        }
        throw new ExpressionException("Unknown property '%s' on %s".formatted(name, type.getSimpleName()));
    }

    private static Method findPublicNoArg(Class<?> type, String name) {
        try {
            Method m = type.getMethod(name);
            if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() == void.class) {
                return null;
            }
            m.trySetAccessible();
            return m;
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ whitelisted methods

    private static Object invoke(MethodCall call, Object target, List<Object> args) {
        if (target == null) {
            return null; // null-safe navigation
        }
        ValueType type = ValueType.of(target);
        String m = call.method();
        if (!MethodWhitelist.isAllowed(type, m, args.size())) {
            throw new ExpressionException("Method '%s' with %d argument(s) is not allowed on %s (allowed: %s)"
                    .formatted(m, args.size(), type.display(), MethodWhitelist.describe(type)));
        }
        return switch (type) {
            case STRING -> stringMethod(target instanceof Enum<?> e ? e.name() : target.toString(), m, args);
            case LIST -> listMethod(asList(target), m, args);
            case MAP -> mapMethod((Map<?, ?>) target, m, args);
            case NUMBER -> numberMethod((Number) target, m);
            default -> throw new IllegalStateException();
        };
    }

    private static Object stringMethod(String s, String m, List<Object> a) {
        return switch (m) {
            case "toUpperCase" -> s.toUpperCase(Locale.ROOT);
            case "toLowerCase" -> s.toLowerCase(Locale.ROOT);
            case "trim" -> s.trim();
            case "length" -> (long) s.length();
            case "isEmpty" -> s.isEmpty();
            case "isBlank" -> s.isBlank();
            case "startsWith" -> a.get(0) != null && s.startsWith(a.get(0).toString());
            case "endsWith" -> a.get(0) != null && s.endsWith(a.get(0).toString());
            case "contains" -> a.get(0) != null && s.contains(a.get(0).toString());
            case "equalsIgnoreCase" -> a.get(0) != null && s.equalsIgnoreCase(a.get(0).toString());
            case "matches" -> a.get(0) != null && s.matches(a.get(0).toString());
            case "substring" -> a.size() == 1
                    ? s.substring(intArg(a.get(0)))
                    : s.substring(intArg(a.get(0)), intArg(a.get(1)));
            default -> throw new IllegalStateException(m);
        };
    }

    private static Object listMethod(List<?> list, String m, List<Object> a) {
        return switch (m) {
            case "size" -> (long) list.size();
            case "isEmpty" -> list.isEmpty();
            case "contains" -> list.stream().anyMatch(item -> valuesEqual(item, a.get(0)));
            default -> throw new IllegalStateException(m);
        };
    }

    private static Object mapMethod(Map<?, ?> map, String m, List<Object> a) {
        return switch (m) {
            case "size" -> (long) map.size();
            case "isEmpty" -> map.isEmpty();
            case "containsKey" -> map.containsKey(a.get(0));
            case "get" -> map.get(a.get(0));
            default -> throw new IllegalStateException(m);
        };
    }

    private static Object numberMethod(Number n, String m) {
        return switch (m) {
            case "abs" -> normalize(toDecimal(n).abs());
            case "round" -> toDecimal(n).setScale(0, java.math.RoundingMode.HALF_UP).longValue();
            default -> throw new IllegalStateException(m);
        };
    }

    private static List<?> asList(Object target) {
        if (target instanceof List<?> l) return l;
        if (target instanceof Collection<?> c) return new ArrayList<>(c);
        int len = Array.getLength(target);
        List<Object> list = new ArrayList<>(len);
        for (int i = 0; i < len; i++) list.add(Array.get(target, i));
        return list;
    }

    private static int intArg(Object o) {
        if (o instanceof Number n) return n.intValue();
        throw new ExpressionException("Expected a number argument but got " + show(o));
    }
}
