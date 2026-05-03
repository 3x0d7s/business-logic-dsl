package dev.kyut.dsl;

import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.builder.Rules;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.engine.RuleEngineReport;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.loader.RuleSetLoader;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.InMemoryRuleRegistry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleEngineSkeletonTest {
    @Test
    void executesRuleFromInternalDsl() {
        AtomicBoolean executed = new AtomicBoolean(false);
        RuleSet ruleSet = Rules.ruleSet()
                .rule("SampleRule", rule -> rule
                        .when(ctx -> (Integer) ctx.require("amount") > 100)
                        .then(ctx -> executed.set(true)))
                .build();

        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(ruleSet);
        RuleEngine engine = new RuleEngine(registry);

        RuleEngineReport report = engine.execute(
                RuleContext.from(
                        java.util.Map.of("amount", 150)
                )
        );

        assertTrue(executed.get());
        assertEquals(1, report.matchedRules());
    }

    @Test
    void parsesAndExecutesRuleFromTextDsl() {
        AtomicBoolean executed = new AtomicBoolean(false);
        BeanResolver resolver = beanName -> new TestActions(executed);
        RuleSetLoader loader = new DefaultRuleSetLoader(new AntlrRuleSetParser(), new RuleSetCompiler(resolver));

        String dsl = """
                rule DiscountRule
                when #amount > 1000
                then testActions.markExecuted()
                """;
        RuleSet rules = loader.load(dsl);

        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(rules);
        RuleEngine engine = new RuleEngine(registry);
        engine.execute(new RuleContext().put("amount", 1500));

        assertTrue(executed.get());
    }

    public static class TestActions {
        private final AtomicBoolean marker;

        public TestActions(AtomicBoolean marker) {
            this.marker = marker;
        }

        public void markExecuted() {
            marker.set(true);
        }
    }
}
