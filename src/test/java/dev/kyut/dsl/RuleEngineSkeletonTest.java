package dev.kyut.dsl;

import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.builder.Rules;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.engine.RuleEngineReport;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.loader.RuleSetLoader;
import dev.kyut.dsl.loader.RuleSetManager;
import dev.kyut.dsl.loader.RuleSetValidationException;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.InMemoryRuleRegistry;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        TestActions actions = new TestActions(executed);
        BeanResolver resolver = beanName -> actions;
        RuleSetLoader loader = new DefaultRuleSetLoader(new AntlrRuleSetParser(), new RuleSetCompiler(resolver));

        String dsl = """
                rule DiscountRule
                when #amount > 1000
                then testActions.markExecutedWithAmount(#amount)
                """;
        RuleSet rules = loader.load(dsl);

        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(rules);
        RuleEngine engine = new RuleEngine(registry);
        engine.execute(new RuleContext().put("amount", 1500));

        assertTrue(executed.get());
        assertEquals(1500, actions.lastAmount.intValue());
    }

    @Test
    void loadsRulesFromClasspath() {
        AtomicBoolean executed = new AtomicBoolean(false);
        TestActions actions = new TestActions(executed);
        RuleSetLoader loader = new DefaultRuleSetLoader(
                new AntlrRuleSetParser(),
                new RuleSetCompiler(beanName -> actions)
        );

        RuleSet rules = loader.loadFromClasspath("rules/test-rules.dsl");
        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(rules);

        RuleEngine engine = new RuleEngine(registry);
        engine.execute(new RuleContext().put("amount", 200));

        assertTrue(executed.get());
    }

    @Test
    void loadsRulesFromFileViaManager() throws Exception {
        AtomicBoolean executed = new AtomicBoolean(false);
        TestActions actions = new TestActions(executed);
        RuleSetLoader loader = new DefaultRuleSetLoader(
                new AntlrRuleSetParser(),
                new RuleSetCompiler(beanName -> actions)
        );
        RuleSetManager manager = new RuleSetManager(loader, new InMemoryRuleRegistry());

        Path dslFile = Files.createTempFile("rules-", ".dsl");
        Files.writeString(dslFile, """
                rule TempFileRule
                when #amount > 50
                then testActions.markExecuted()
                """);

        RuleSet loaded = manager.loadAndReplaceFromFile(dslFile);
        assertEquals(1, loaded.rules().size());
    }

    @Test
    void failsOnDuplicateRuleNames() {
        RuleSetLoader loader = new DefaultRuleSetLoader(
                new AntlrRuleSetParser(),
                new RuleSetCompiler(beanName -> new TestActions(new AtomicBoolean(false)))
        );
        String dsl = """
                rule SameName
                when #amount > 10
                then testActions.markExecuted()
                rule SameName
                when #amount > 20
                then testActions.markExecuted()
                """;

        assertThrows(RuleSetValidationException.class, () -> loader.load(dsl));
    }

    public static class TestActions {
        private final AtomicBoolean marker;
        private Number lastAmount;

        public TestActions(AtomicBoolean marker) {
            this.marker = marker;
        }

        public void markExecuted() {
            marker.set(true);
        }

        public void markExecutedWithAmount(Number amount) {
            lastAmount = amount;
            marker.set(true);
        }
    }
}
