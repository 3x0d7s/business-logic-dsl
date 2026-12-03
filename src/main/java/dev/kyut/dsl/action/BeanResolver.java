package dev.kyut.dsl.action;

import java.util.Optional;

public interface BeanResolver {
    Object resolve(String beanName);

    /**
     * Type of the bean without side effects, used by the static analyzer to verify that the
     * methods referenced in {@code then} clauses exist. Empty if the bean is unknown.
     */
    default Optional<Class<?>> resolveType(String beanName) {
        try {
            return Optional.ofNullable(resolve(beanName)).map(Object::getClass);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
