package dev.kyut.dsl.analysis.logic;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Abstract value of one context variable inside a conjunction of atomic conditions.
 * <p>
 * Represents the set of concrete values {@code v} such that
 * <pre>
 *   nullness = MUST_BE_NULL      =>  v = null
 *   nullness = MUST_NOT_BE_NULL  =>  v != null
 *   interval != null             =>  v is a number and v ∈ interval
 *   allowed  != null             =>  v ∈ allowed
 *   v ∉ excluded
 * </pre>
 * The domain is closed under intersection, which is all that the conjunctive (box) representation needs.
 * Values are normalized: numbers to {@link BigDecimal} without trailing zeros, enums and char sequences
 * to {@link String}.
 */
public final class VarConstraint {

    public enum Nullness { UNKNOWN, MUST_BE_NULL, MUST_NOT_BE_NULL }

    public static final VarConstraint TOP = new VarConstraint(Nullness.UNKNOWN, null, null, Set.of());

    private final Nullness nullness;
    private final Interval interval;
    private final Set<Object> allowed;
    private final Set<Object> excluded;

    private VarConstraint(Nullness nullness, Interval interval, Set<Object> allowed, Set<Object> excluded) {
        this.nullness = nullness;
        this.interval = interval;
        this.allowed = allowed == null ? null : Set.copyOf(allowed);
        this.excluded = Set.copyOf(excluded);
    }

    // ------------------------------------------------------------------ factories

    public static VarConstraint isNull() {
        return new VarConstraint(Nullness.MUST_BE_NULL, null, null, Set.of());
    }

    public static VarConstraint notNull() {
        return new VarConstraint(Nullness.MUST_NOT_BE_NULL, null, null, Set.of());
    }

    public static VarConstraint interval(Interval interval) {
        return new VarConstraint(Nullness.MUST_NOT_BE_NULL, interval, null, Set.of());
    }

    public static VarConstraint oneOf(Set<?> values) {
        Set<Object> normalized = new LinkedHashSet<>();
        boolean containsNull = false;
        for (Object v : values) {
            if (v == null) containsNull = true;
            else normalized.add(normalize(v));
        }
        if (containsNull && normalized.isEmpty()) return isNull();
        if (containsNull) return new VarConstraint(Nullness.UNKNOWN, null, null, Set.of()); // approximation
        return new VarConstraint(Nullness.MUST_NOT_BE_NULL, null, normalized, Set.of());
    }

    public static VarConstraint noneOf(Set<?> values) {
        Set<Object> normalized = new LinkedHashSet<>();
        boolean containsNull = false;
        for (Object v : values) {
            if (v == null) containsNull = true;
            else normalized.add(normalize(v));
        }
        return new VarConstraint(containsNull ? Nullness.MUST_NOT_BE_NULL : Nullness.UNKNOWN, null, null, normalized);
    }

    public static Object normalize(Object value) {
        if (value instanceof BigDecimal d) return d.stripTrailingZeros();
        if (value instanceof Number n) return dev.kyut.dsl.expr.ExpressionEvaluator.toDecimal(n).stripTrailingZeros();
        if (value instanceof Enum<?> e) return e.name();
        if (value instanceof CharSequence s) return s.toString();
        return value;
    }

    // ------------------------------------------------------------------ lattice operations

    public VarConstraint intersect(VarConstraint other) {
        Nullness n;
        if (nullness == Nullness.UNKNOWN) n = other.nullness;
        else if (other.nullness == Nullness.UNKNOWN || other.nullness == nullness) n = nullness;
        else return bottom();

        Interval i = interval == null ? other.interval
                : other.interval == null ? interval : interval.intersect(other.interval);

        Set<Object> a;
        if (allowed == null) a = other.allowed;
        else if (other.allowed == null) a = allowed;
        else {
            a = new LinkedHashSet<>(allowed);
            a.retainAll(other.allowed);
        }
        Set<Object> e = new LinkedHashSet<>(excluded);
        e.addAll(other.excluded);
        return new VarConstraint(n, i, a, e);
    }

    private static VarConstraint bottom() {
        return new VarConstraint(Nullness.MUST_BE_NULL, Interval.EMPTY, Set.of(), Set.of());
    }

    /** True if no concrete value satisfies the constraint. */
    public boolean isEmpty() {
        if (nullness == Nullness.MUST_BE_NULL) {
            return interval != null || (allowed != null);
        }
        if (interval != null && interval.isEmpty()) return true;
        if (allowed != null) {
            return allowed.stream().noneMatch(this::admitsNonNull);
        }
        if (interval != null && interval.isSinglePoint()) {
            return excluded.contains(interval.lower());
        }
        return false;
    }

    private boolean admitsNonNull(Object v) {
        if (excluded.contains(v)) return false;
        if (interval != null) {
            return v instanceof BigDecimal d && interval.contains(d);
        }
        return true;
    }

    /**
     * Sound check of {@code this ⊇ other}: returns true only if every value admitted by {@code other}
     * is admitted by {@code this}.
     */
    public boolean contains(VarConstraint other) {
        if (other.isEmpty()) return true;
        if (this == TOP || isTop()) return true;
        // nullness
        if (nullness == Nullness.MUST_BE_NULL && other.nullness != Nullness.MUST_BE_NULL) return false;
        if (nullness == Nullness.MUST_NOT_BE_NULL && other.nullness != Nullness.MUST_NOT_BE_NULL) return false;
        if (other.nullness == Nullness.MUST_BE_NULL) {
            return nullness != Nullness.MUST_NOT_BE_NULL && interval == null && allowed == null;
        }
        // other admits a finite set: check element-wise
        if (other.allowed != null) {
            return other.allowed.stream().filter(other::admitsNonNull).allMatch(this::admitsNonNull);
        }
        if (allowed != null) {
            return false; // this is finite, other is infinite
        }
        if (interval != null) {
            if (other.interval == null || !interval.contains(other.interval)) return false;
        }
        // every value excluded by this must also be excluded (or outside) in other
        for (Object x : excluded) {
            boolean outside = other.excluded.contains(x)
                    || (other.interval != null && !(x instanceof BigDecimal d && other.interval.contains(d)));
            if (!outside) return false;
        }
        return true;
    }

    public boolean isTop() {
        return nullness == Nullness.UNKNOWN && interval == null && allowed == null && excluded.isEmpty();
    }

    // ------------------------------------------------------------------ witness generation

    /**
     * Picks a concrete value admitted by this constraint.
     *
     * @param typeHint declared type of the variable, if any (number/string/boolean)
     */
    public Object sample(String typeHint) {
        if (nullness == Nullness.MUST_BE_NULL) return null;
        if (allowed != null) {
            return allowed.stream().filter(this::admitsNonNull).findFirst().map(VarConstraint::denormalize).orElse(null);
        }
        if (interval != null || "number".equals(typeHint)) {
            Interval i = interval == null ? Interval.ALL : interval;
            for (BigDecimal candidate : i.candidates()) {
                if (!excluded.contains(candidate.stripTrailingZeros())) {
                    return denormalize(candidate);
                }
            }
            return null;
        }
        if ("boolean".equals(typeHint) || excluded.contains(Boolean.TRUE) || excluded.contains(Boolean.FALSE)) {
            if (!excluded.contains(Boolean.TRUE)) return Boolean.TRUE;
            if (!excluded.contains(Boolean.FALSE)) return Boolean.FALSE;
            return null;
        }
        String base = excluded.stream().filter(String.class::isInstance).findFirst().map(s -> "NOT_" + s).orElse("value");
        String candidate = base;
        int n = 1;
        while (excluded.contains(candidate)) {
            candidate = base + n++;
        }
        return candidate;
    }

    private static Object denormalize(Object v) {
        if (v instanceof BigDecimal d) {
            return dev.kyut.dsl.expr.ExpressionEvaluator.normalize(d);
        }
        return v;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof VarConstraint c && nullness == c.nullness && Objects.equals(interval, c.interval)
                && Objects.equals(allowed, c.allowed) && excluded.equals(c.excluded);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nullness, interval, allowed, excluded);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (nullness != Nullness.UNKNOWN) sb.append(nullness).append(' ');
        if (interval != null) sb.append(interval).append(' ');
        if (allowed != null) sb.append("in ").append(allowed).append(' ');
        if (!excluded.isEmpty()) sb.append("not in ").append(excluded);
        return sb.toString().isBlank() ? "any" : sb.toString().trim();
    }
}
