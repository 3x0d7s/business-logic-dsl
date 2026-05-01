package dev.kyut.dsl.action;

import org.springframework.context.ApplicationContext;

import java.util.Objects;

public class SpringBeanResolver implements BeanResolver {
    private final ApplicationContext applicationContext;

    public SpringBeanResolver(ApplicationContext applicationContext) {
        this.applicationContext = Objects.requireNonNull(applicationContext, "applicationContext cannot be null");
    }

    @Override
    public Object resolve(String beanName) {
        return applicationContext.getBean(beanName);
    }
}
