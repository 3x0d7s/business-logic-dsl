package dev.kyut.dsl.spring;

import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.action.SpringBeanResolver;
import dev.kyut.dsl.analysis.RuleSetAnalyzer;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.loader.DefaultRuleSetValidator;
import dev.kyut.dsl.loader.RuleSetLoader;
import dev.kyut.dsl.loader.RuleSetManager;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.parser.RuleSetParser;
import dev.kyut.dsl.registry.RuleRegistry;
import dev.kyut.dsl.registry.VersionedRuleRegistry;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BusinessLogicDslConfiguration {
    @Bean
    public BeanResolver beanResolver(ApplicationContext applicationContext) {
        return new SpringBeanResolver(applicationContext);
    }

    @Bean
    public RuleSetParser ruleSetParser() {
        return new AntlrRuleSetParser();
    }

    @Bean
    public RuleSetCompiler ruleSetCompiler(BeanResolver beanResolver) {
        return new RuleSetCompiler(beanResolver);
    }

    @Bean
    public RuleSetAnalyzer ruleSetAnalyzer(BeanResolver beanResolver) {
        return new RuleSetAnalyzer(beanResolver);
    }

    @Bean
    public RuleSetLoader ruleSetLoader(RuleSetParser parser, RuleSetCompiler compiler, RuleSetAnalyzer analyzer) {
        return new DefaultRuleSetLoader(parser, compiler, new DefaultRuleSetValidator(),
                Thread.currentThread().getContextClassLoader(), analyzer, DefaultRuleSetLoader.LoaderPolicy.defaults());
    }

    @Bean
    public RuleRegistry ruleRegistry() {
        return new VersionedRuleRegistry();
    }

    @Bean
    public RuleEngine ruleEngine(RuleRegistry ruleRegistry) {
        return new RuleEngine(ruleRegistry);
    }

    @Bean
    public RuleSetManager ruleSetManager(RuleSetLoader loader, RuleRegistry registry) {
        return new RuleSetManager(loader, registry);
    }
}
