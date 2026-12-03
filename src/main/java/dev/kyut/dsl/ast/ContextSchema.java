package dev.kyut.dsl.ast;

import dev.kyut.dsl.expr.ValueType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Optional declaration of the variables available in the rule context:
 * {@code context { amount: number, vip: boolean }}. When declared, the analyzer type-checks
 * every rule against it.
 */
public record ContextSchema(List<Field> fields, SourcePosition position) {

    public record Field(String name, String typeName, SourcePosition position) {
        public Optional<ValueType> type() {
            return ValueType.parse(typeName);
        }
    }

    public ContextSchema {
        fields = List.copyOf(fields);
    }

    public static ContextSchema none() {
        return new ContextSchema(List.of(), null);
    }

    public boolean isDeclared() {
        return position != null;
    }

    public Map<String, ValueType> types() {
        Map<String, ValueType> types = new LinkedHashMap<>();
        for (Field f : fields) {
            types.put(f.name(), f.type().orElse(ValueType.ANY));
        }
        return types;
    }
}
