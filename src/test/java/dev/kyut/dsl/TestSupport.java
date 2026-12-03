package dev.kyut.dsl;

import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.analysis.AnalysisReport;
import dev.kyut.dsl.analysis.RuleSetAnalyzer;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.InMemoryRuleRegistry;

import java.util.Map;

final class TestSupport {
    private TestSupport() {
    }

    static AnalysisReport analyze(String dsl) {
        return new RuleSetAnalyzer().analyze(new AntlrRuleSetParser().parse(dsl));
    }

    static AnalysisReport analyze(String dsl, Map<String, Object> beans) {
        return new RuleSetAnalyzer(resolver(beans)).analyze(new AntlrRuleSetParser().parse(dsl));
    }

    static BeanResolver resolver(Map<String, Object> beans) {
        return name -> {
            Object bean = beans.get(name);
            if (bean == null) throw new IllegalArgumentException("No bean " + name);
            return bean;
        };
    }

    static DefaultRuleSetLoader loader(Map<String, Object> beans) {
        return new DefaultRuleSetLoader(new AntlrRuleSetParser(), new RuleSetCompiler(resolver(beans)));
    }

    static RuleEngine engine(RuleSet rules) {
        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(rules);
        return new RuleEngine(registry);
    }
}
