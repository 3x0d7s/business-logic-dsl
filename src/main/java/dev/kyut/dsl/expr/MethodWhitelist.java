package dev.kyut.dsl.expr;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Explicit list of side-effect-free methods that DSL expressions may call.
 * Shared by the interpreter (runtime check) and the static analyzer (load-time check).
 */
public final class MethodWhitelist {

    /** Method signature: allowed arities and the static result type. */
    public record Signature(Set<Integer> arities, ValueType resultType) {
    }

    private static final Map<ValueType, Map<String, Signature>> METHODS = Map.of(
            ValueType.STRING, Map.ofEntries(
                    Map.entry("toUpperCase", sig(ValueType.STRING, 0)),
                    Map.entry("toLowerCase", sig(ValueType.STRING, 0)),
                    Map.entry("trim", sig(ValueType.STRING, 0)),
                    Map.entry("length", sig(ValueType.NUMBER, 0)),
                    Map.entry("isEmpty", sig(ValueType.BOOLEAN, 0)),
                    Map.entry("isBlank", sig(ValueType.BOOLEAN, 0)),
                    Map.entry("startsWith", sig(ValueType.BOOLEAN, 1)),
                    Map.entry("endsWith", sig(ValueType.BOOLEAN, 1)),
                    Map.entry("contains", sig(ValueType.BOOLEAN, 1)),
                    Map.entry("equalsIgnoreCase", sig(ValueType.BOOLEAN, 1)),
                    Map.entry("matches", sig(ValueType.BOOLEAN, 1)),
                    Map.entry("substring", sig(ValueType.STRING, 1, 2))
            ),
            ValueType.LIST, Map.of(
                    "size", sig(ValueType.NUMBER, 0),
                    "isEmpty", sig(ValueType.BOOLEAN, 0),
                    "contains", sig(ValueType.BOOLEAN, 1)
            ),
            ValueType.MAP, Map.of(
                    "size", sig(ValueType.NUMBER, 0),
                    "isEmpty", sig(ValueType.BOOLEAN, 0),
                    "containsKey", sig(ValueType.BOOLEAN, 1),
                    "get", sig(ValueType.ANY, 1)
            ),
            ValueType.NUMBER, Map.of(
                    "abs", sig(ValueType.NUMBER, 0),
                    "round", sig(ValueType.NUMBER, 0)
            )
    );

    private MethodWhitelist() {
    }

    private static Signature sig(ValueType result, Integer... arities) {
        return new Signature(Set.of(arities), result);
    }

    public static boolean isAllowed(ValueType receiver, String method, int arity) {
        Signature s = METHODS.getOrDefault(receiver, Map.of()).get(method);
        return s != null && s.arities().contains(arity);
    }

    /** Signature for a receiver type; for ANY the method is looked up across all types. */
    public static Signature lookup(ValueType receiver, String method) {
        if (receiver == ValueType.ANY) {
            return METHODS.values().stream()
                    .map(m -> m.get(method))
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }
        return METHODS.getOrDefault(receiver, Map.of()).get(method);
    }

    public static String describe(ValueType receiver) {
        Map<String, Signature> m = METHODS.getOrDefault(receiver, Map.of());
        return m.isEmpty() ? "none" : new TreeMap<>(m).keySet().stream().collect(Collectors.joining(", "));
    }
}
