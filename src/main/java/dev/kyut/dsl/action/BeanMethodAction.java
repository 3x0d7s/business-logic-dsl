package dev.kyut.dsl.action;

import dev.kyut.dsl.core.Action;
import dev.kyut.dsl.core.RuleContext;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Objects;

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

    @Override
    public void execute(RuleContext context) {
        Object bean = beanResolver.resolve(beanName);
        Method method = findMethod(bean.getClass(), methodName, args.length);
        Object[] resolvedArgs = resolveArguments(context);
        try {
            method.invoke(bean, resolvedArgs);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to invoke %s.%s".formatted(beanName, methodName), e);
        }
    }

    private Method findMethod(Class<?> beanType, String name, int argCount) {
        return Arrays.stream(beanType.getMethods())
                .filter(m -> m.getName().equals(name))
                .filter(m -> m.getParameterCount() == argCount)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Method '%s' with %d args not found on bean type %s"
                                .formatted(name, argCount, beanType.getName())
                ));
    }

    private Object[] resolveArguments(RuleContext context) {
        Object[] resolved = Arrays.copyOf(args, args.length);
        for (int i = 0; i < resolved.length; i++) {
            if (resolved[i] instanceof ContextValueRef ref) {
                resolved[i] = context.get(ref.key());
            }
        }
        return resolved;
    }
}
