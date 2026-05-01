package dev.kyut.dsl.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class RuleContext {
    private final Map<String, Object> values;

    public RuleContext() {
        this.values = new HashMap<>();
    }

    public RuleContext(Map<String, Object> initialValues) {
        this.values = new HashMap<>(initialValues);
    }

    public static RuleContext from(Map<String, Object> initialValues) {
        return new RuleContext(initialValues);
    }

    public RuleContext put(String key, Object value) {
        values.put(key, value);
        return this;
    }

    public Object get(String key) {
        return values.get(key);
    }

    public <T> T get(String key, Class<T> targetType) {
        Object value = values.get(key);
        if (value == null) {
            return null;
        }
        if (!targetType.isInstance(value)) {
            throw new IllegalArgumentException("Key '%s' is not %s".formatted(key, targetType.getSimpleName()));
        }
        return targetType.cast(value);
    }

    public Object require(String key) {
        Object value = values.get(key);
        return Objects.requireNonNull(value, "Missing required context value: " + key);
    }

    public Map<String, Object> asMap() {
        return Collections.unmodifiableMap(values);
    }
}
