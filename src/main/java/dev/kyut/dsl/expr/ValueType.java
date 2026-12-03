package dev.kyut.dsl.expr;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Static types of the DSL type system. ANY is the top type (unknown / dynamic). */
public enum ValueType {
    NUMBER, STRING, BOOLEAN, LIST, MAP, ANY, NULL;

    public static Optional<ValueType> parse(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "number", "int", "integer", "long", "decimal", "double" -> Optional.of(NUMBER);
            case "string", "text" -> Optional.of(STRING);
            case "boolean", "bool" -> Optional.of(BOOLEAN);
            case "list", "collection" -> Optional.of(LIST);
            case "map", "object" -> Optional.of(MAP);
            case "any" -> Optional.of(ANY);
            default -> Optional.empty();
        };
    }

    public static ValueType of(Object value) {
        if (value == null) return NULL;
        if (value instanceof Number) return NUMBER;
        if (value instanceof CharSequence || value instanceof Character || value instanceof Enum<?>) return STRING;
        if (value instanceof Boolean) return BOOLEAN;
        if (value instanceof Collection<?> || value.getClass().isArray()) return LIST;
        if (value instanceof Map<?, ?>) return MAP;
        return ANY;
    }

    /** Whether a value of type {@code other} can be compared with a value of this type. */
    public boolean comparableWith(ValueType other) {
        return this == ANY || other == ANY || this == NULL || other == NULL || this == other;
    }

    public String display() {
        return name().toLowerCase(Locale.ROOT);
    }
}
