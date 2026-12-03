package dev.kyut.dsl.action;

import org.springframework.context.ApplicationContext;

import java.util.Objects;
import java.util.Optional;

public class SpringBeanResolver implements BeanResolver {
    private final ApplicationContext applicationContext;

    public SpringBeanResolver(ApplicationContext applicationContext) {
        this.applicationContext = Objects.requireNonNull(applicationContext, "applicationContext cannot be null");
    }

    @Override
    public Object resolve(String beanName) {
        return applicationContext.getBean(beanName);
    }

    @Override
    public Optional<Class<?>> resolveType(String beanName) {
        if (!applicationContext.containsBean(beanName)) {
            return Optional.empty();
        }
        return Optional.ofNullable(applicationContext.getType(beanName));
    }
}
