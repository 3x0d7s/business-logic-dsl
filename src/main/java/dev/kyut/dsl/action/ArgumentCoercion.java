package dev.kyut.dsl.action;

import dev.kyut.dsl.expr.ExpressionEvaluator;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;

/**
 * Converts DSL values to Java parameter types when invoking bean methods
 * (e.g. a DSL number to {@code int}, {@code BigDecimal}, {@code Long}; a string to an enum).
 */
public final class ArgumentCoercion {
    private static final Map<Class<?>, Class<?>> BOXED = Map.of(
            int.class, Integer.class, long.class, Long.class, double.class, Double.class,
            float.class, Float.class, short.class, Short.class, byte.class, Byte.class,
            boolean.class, Boolean.class, char.class, Character.class);

    /** Marker for "cannot convert". */
    public static final Object INCOMPATIBLE = new Object();

    private ArgumentCoercion() {
    }

    /** @return converted value or {@link #INCOMPATIBLE} */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object coerce(Object value, Class<?> target) {
        if (value == null) {
            return target.isPrimitive() ? INCOMPATIBLE : null;
        }
        Class<?> boxed = target.isPrimitive() ? BOXED.get(target) : target;
        if (boxed.isInstance(value)) {
            return value;
        }
        if (value instanceof Number n) {
            BigDecimal d = ExpressionEvaluator.toDecimal(n);
            try {
                if (boxed == Integer.class) return d.intValueExact();
                if (boxed == Long.class) return d.longValueExact();
                if (boxed == Short.class) return d.shortValueExact();
                if (boxed == Byte.class) return d.byteValueExact();
            } catch (ArithmeticException e) {
                return INCOMPATIBLE;
            }
            if (boxed == Double.class) return d.doubleValue();
            if (boxed == Float.class) return d.floatValue();
            if (boxed == BigDecimal.class) return d;
            if (boxed == BigInteger.class) return d.toBigInteger();
            return INCOMPATIBLE;
        }
        if (boxed.isEnum() && value instanceof CharSequence s) {
            try {
                return Enum.valueOf((Class<Enum>) boxed, s.toString());
            } catch (IllegalArgumentException e) {
                return INCOMPATIBLE;
            }
        }
        if (boxed == String.class && (value instanceof Enum<?> || value instanceof Character)) {
            return value instanceof Enum<?> e ? e.name() : value.toString();
        }
        return INCOMPATIBLE;
    }

    /** 2 = exact type, 1 = convertible, 0 = incompatible. */
    public static int score(Object value, Class<?> target) {
        if (value == null) {
            return target.isPrimitive() ? 0 : 1;
        }
        Class<?> boxed = target.isPrimitive() ? BOXED.get(target) : target;
        if (boxed == value.getClass()) return 2;
        return coerce(value, target) == INCOMPATIBLE ? 0 : 1;
    }
}
