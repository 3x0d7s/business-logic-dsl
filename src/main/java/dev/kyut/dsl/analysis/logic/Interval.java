package dev.kyut.dsl.analysis.logic;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Numeric interval with open/closed, possibly infinite ({@code null}) bounds. */
public record Interval(BigDecimal lower, boolean lowerInclusive, BigDecimal upper, boolean upperInclusive) {

    public static final Interval ALL = new Interval(null, false, null, false);
    public static final Interval EMPTY = new Interval(BigDecimal.ONE, false, BigDecimal.ZERO, false);

    public static Interval greaterThan(BigDecimal v, boolean inclusive) {
        return new Interval(v, inclusive, null, false);
    }

    public static Interval lessThan(BigDecimal v, boolean inclusive) {
        return new Interval(null, false, v, inclusive);
    }

    public static Interval point(BigDecimal v) {
        return new Interval(v, true, v, true);
    }

    public boolean isEmpty() {
        if (lower == null || upper == null) return false;
        int cmp = lower.compareTo(upper);
        return cmp > 0 || (cmp == 0 && !(lowerInclusive && upperInclusive));
    }

    public boolean isSinglePoint() {
        return lower != null && upper != null && lower.compareTo(upper) == 0 && lowerInclusive && upperInclusive;
    }

    public Interval intersect(Interval o) {
        BigDecimal lo;
        boolean loInc;
        if (lower == null) { lo = o.lower; loInc = o.lowerInclusive; }
        else if (o.lower == null) { lo = lower; loInc = lowerInclusive; }
        else {
            int c = lower.compareTo(o.lower);
            lo = c >= 0 ? lower : o.lower;
            loInc = c > 0 ? lowerInclusive : c < 0 ? o.lowerInclusive : lowerInclusive && o.lowerInclusive;
        }
        BigDecimal hi;
        boolean hiInc;
        if (upper == null) { hi = o.upper; hiInc = o.upperInclusive; }
        else if (o.upper == null) { hi = upper; hiInc = upperInclusive; }
        else {
            int c = upper.compareTo(o.upper);
            hi = c <= 0 ? upper : o.upper;
            hiInc = c < 0 ? upperInclusive : c > 0 ? o.upperInclusive : upperInclusive && o.upperInclusive;
        }
        return new Interval(lo, loInc, hi, hiInc);
    }

    public boolean contains(BigDecimal v) {
        if (lower != null) {
            int c = v.compareTo(lower);
            if (c < 0 || (c == 0 && !lowerInclusive)) return false;
        }
        if (upper != null) {
            int c = v.compareTo(upper);
            if (c > 0 || (c == 0 && !upperInclusive)) return false;
        }
        return true;
    }

    /** this ⊇ o */
    public boolean contains(Interval o) {
        if (o.isEmpty()) return true;
        if (lower != null) {
            if (o.lower == null) return false;
            int c = o.lower.compareTo(lower);
            if (c < 0 || (c == 0 && o.lowerInclusive && !lowerInclusive)) return false;
        }
        if (upper != null) {
            if (o.upper == null) return false;
            int c = o.upper.compareTo(upper);
            if (c > 0 || (c == 0 && o.upperInclusive && !upperInclusive)) return false;
        }
        return true;
    }

    /** A few concrete members, "nice" (integral) values first. */
    public List<BigDecimal> candidates() {
        List<BigDecimal> out = new ArrayList<>();
        if (isEmpty()) return out;
        if (lower == null && upper == null) {
            out.add(BigDecimal.ZERO);
            out.add(BigDecimal.ONE);
            out.add(BigDecimal.TEN);
        } else if (lower == null) {
            BigDecimal base = upper.setScale(0, RoundingMode.FLOOR);
            out.add(upperInclusive ? upper : base.compareTo(upper) == 0 ? base.subtract(BigDecimal.ONE) : base);
            out.add(base.subtract(BigDecimal.ONE));
            out.add(base.subtract(BigDecimal.TEN));
        } else if (upper == null) {
            BigDecimal base = lower.setScale(0, RoundingMode.CEILING);
            out.add(lowerInclusive ? lower : base.compareTo(lower) == 0 ? base.add(BigDecimal.ONE) : base);
            out.add(base.add(BigDecimal.ONE));
            out.add(base.add(BigDecimal.TEN));
        } else {
            BigDecimal ceil = lower.setScale(0, RoundingMode.CEILING);
            if (lowerInclusive) out.add(lower);
            out.add(ceil.compareTo(lower) == 0 ? ceil.add(BigDecimal.ONE) : ceil);
            out.add(lower.add(upper).divide(BigDecimal.valueOf(2)));
            if (upperInclusive) out.add(upper);
        }
        return out.stream().filter(this::contains).distinct().toList();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Interval i && cmpEq(lower, i.lower) && cmpEq(upper, i.upper)
                && lowerInclusive == i.lowerInclusive && upperInclusive == i.upperInclusive;
    }

    private static boolean cmpEq(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(lower == null ? null : lower.stripTrailingZeros(), lowerInclusive,
                upper == null ? null : upper.stripTrailingZeros(), upperInclusive);
    }

    @Override
    public String toString() {
        return (lowerInclusive ? "[" : "(") + (lower == null ? "-inf" : lower.toPlainString()) + ", "
                + (upper == null ? "+inf" : upper.toPlainString()) + (upperInclusive ? "]" : ")");
    }
}
