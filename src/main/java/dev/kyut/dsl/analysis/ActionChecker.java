package dev.kyut.dsl.analysis;

import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.ast.ActionNode;
import dev.kyut.dsl.expr.ValueType;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Verifies at load time that every {@code then bean.method(...)} refers to an existing bean and a public
 * method with a compatible signature — errors that the v1 engine discovered only when the rule fired.
 */
final class ActionChecker {
    private static final Set<Class<?>> NUMERIC = Set.of(int.class, long.class, double.class, float.class, short.class,
            byte.class, Integer.class, Long.class, Double.class, Float.class, Short.class, Byte.class,
            BigDecimal.class, BigInteger.class, Number.class);

    private final BeanResolver resolver;

    ActionChecker(BeanResolver resolver) {
        this.resolver = resolver;
    }

    void check(String ruleName, ActionNode action, List<ValueType> argTypes, List<Diagnostic> out) {
        Optional<Class<?>> type = resolver.resolveType(action.beanName());
        if (type.isEmpty()) {
            out.add(Diagnostic.of(Severity.ERROR, "UNKNOWN_BEAN", ruleName, action.position(),
                    "bean '%s' does not exist".formatted(action.beanName())));
            return;
        }
        List<Method> sameName = Arrays.stream(type.get().getMethods())
                .filter(m -> m.getName().equals(action.methodName()))
                .toList();
        if (sameName.isEmpty()) {
            Set<String> available = new TreeSet<>();
            for (Method m : type.get().getDeclaredMethods()) {
                if (java.lang.reflect.Modifier.isPublic(m.getModifiers())) available.add(m.getName());
            }
            String hint = TypeChecker.closest(action.methodName(), available);
            out.add(Diagnostic.of(Severity.ERROR, "UNKNOWN_METHOD", ruleName, action.position(),
                    "bean '%s' (%s) has no public method '%s'%s".formatted(action.beanName(),
                            type.get().getSimpleName(), action.methodName(),
                            hint == null ? "" : " (did you mean '" + hint + "'?)")));
            return;
        }
        List<Method> sameArity = sameName.stream().filter(m -> m.getParameterCount() == argTypes.size()).toList();
        if (sameArity.isEmpty()) {
            out.add(Diagnostic.of(Severity.ERROR, "ACTION_ARITY", ruleName, action.position(),
                    "%s.%s is called with %d argument(s) but accepts %s".formatted(action.beanName(),
                            action.methodName(), argTypes.size(),
                            sameName.stream().map(m -> String.valueOf(m.getParameterCount())).distinct().toList())));
            return;
        }
        boolean anyCompatible = sameArity.stream().anyMatch(m -> compatible(m.getParameterTypes(), argTypes));
        if (!anyCompatible) {
            out.add(Diagnostic.of(Severity.ERROR, "ACTION_ARGUMENT_TYPE", ruleName, action.position(),
                    "%s cannot accept arguments of types %s (signature: %s)".formatted(action.render(),
                            argTypes.stream().map(ValueType::display).toList(),
                            Arrays.stream(sameArity.get(0).getParameterTypes()).map(Class::getSimpleName).toList())));
        }
    }

    private static boolean compatible(Class<?>[] params, List<ValueType> args) {
        for (int i = 0; i < params.length; i++) {
            if (!compatible(params[i], args.get(i))) return false;
        }
        return true;
    }

    private static boolean compatible(Class<?> p, ValueType t) {
        if (p == Object.class || t == ValueType.ANY) return true;
        return switch (t) {
            case NULL -> !p.isPrimitive();
            case NUMBER -> NUMERIC.contains(p);
            case STRING -> CharSequence.class.isAssignableFrom(p) || p.isEnum();
            case BOOLEAN -> p == boolean.class || p == Boolean.class;
            case LIST -> Iterable.class.isAssignableFrom(p) || p.isArray();
            case MAP -> java.util.Map.class.isAssignableFrom(p);
            default -> true;
        };
    }
}
