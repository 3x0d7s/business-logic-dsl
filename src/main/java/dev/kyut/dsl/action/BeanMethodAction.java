package dev.kyut.dsl.action;

import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.ExpressionEvaluator;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Invokes {@code bean.method(args)} on a component resolved by {@link BeanResolver}.
 * Arguments may be constants, {@link ContextValueRef}s or DSL expressions ({@link Expr}), evaluated
 * against the rule context at execution time. Overloads are resolved by name, arity and the runtime
 * types of the arguments, with numeric/enum conversion ({@link ArgumentCoercion}).
 */
public class BeanMethodAction implements Action {
    private final String beanName;
    private final String methodName;
    private final Object[] args;
    private final BeanResolver beanResolver;

    public BeanMethodAction(String beanName, String methodName, Object[] args, BeanResolver beanResolver) {
        this.beanName = Objects.requireNonNull(beanName, "beanName cannot be null");
        this.methodName = Objects.requireNonNull(methodName, "methodName cannot be null");
        this.args = args == null ? new Object[0] : Arrays.copyOf(args, args.length);
        this.beanResolver = Objects.requireNonNull(beanResolver, "beanResolver cannot be null");
    }

    public static BeanMethodAction of(String beanName, String methodName, BeanResolver beanResolver, Object... args) {
        return new BeanMethodAction(beanName, methodName, args, beanResolver);
    }

    public String beanName() {
        return beanName;
    }

    public String methodName() {
        return methodName;
    }

    public List<Object> arguments() {
        return List.of(args).stream().map(a -> (Object) a).toList();
    }

    @Override
    public void execute(RuleContext context) {
        Object bean = beanResolver.resolve(beanName);
        Object[] values = resolveArguments(context);
        Method method = findMethod(bean.getClass(), values);
        Object[] converted = new Object[values.length];
        Class<?>[] types = method.getParameterTypes();
        for (int i = 0; i < values.length; i++) {
            converted[i] = ArgumentCoercion.coerce(values[i], types[i]);
        }
        try {
            method.invoke(bean, converted);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            // business exceptions thrown by the action (e.g. a domain "rule violated" exception)
            // reach the caller unchanged, so existing exception handlers keep working
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Action %s.%s failed: %s".formatted(beanName, methodName, cause.getMessage()), cause);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke %s.%s".formatted(beanName, methodName), e);
        }
    }

    private Method findMethod(Class<?> beanType, Object[] values) {
        Method best = null;
        int bestScore = -1;
        boolean sameArityExists = false;
        for (Method m : beanType.getMethods()) {
            if (!m.getName().equals(methodName) || m.getParameterCount() != values.length) {
                continue;
            }
            sameArityExists = true;
            int score = 0;
            Class<?>[] types = m.getParameterTypes();
            for (int i = 0; i < values.length && score >= 0; i++) {
                int s = ArgumentCoercion.score(values[i], types[i]);
                score = s == 0 ? -1 : score + s;
            }
            if (score > bestScore) {
                best = m;
                bestScore = score;
            }
        }
        if (!sameArityExists) {
            throw new IllegalArgumentException("Method '%s' with %d args not found on bean type %s"
                    .formatted(methodName, values.length, beanType.getName()));
        }
        if (best == null) {
            throw new IllegalArgumentException("Method '%s.%s' cannot accept arguments (%s)".formatted(
                    beanName, methodName, Arrays.stream(values)
                            .map(v -> v == null ? "null" : v.getClass().getSimpleName())
                            .collect(Collectors.joining(", "))));
        }
        best.trySetAccessible();
        return best;
    }

    private Object[] resolveArguments(RuleContext context) {
        Object[] resolved = Arrays.copyOf(args, args.length);
        for (int i = 0; i < resolved.length; i++) {
            if (resolved[i] instanceof ContextValueRef ref) {
                resolved[i] = context.get(ref.key());
            } else if (resolved[i] instanceof Expr expr) {
                resolved[i] = ExpressionEvaluator.evaluate(expr, context.asMap());
            }
        }
        return resolved;
    }

    @Override
    public String toString() {
        return beanName + "." + methodName + Arrays.stream(args)
                .map(a -> a instanceof Expr e ? e.render() : String.valueOf(a))
                .collect(Collectors.joining(", ", "(", ")"));
    }
}
