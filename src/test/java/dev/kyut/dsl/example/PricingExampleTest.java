package dev.kyut.dsl.example;

import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.loader.LoadResult;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.InMemoryRuleRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PricingExampleTest {
    @Test
    void fixedPolicyIsCleanAndPricesOrders() {
        PricingActions pricing = new PricingActions();
        DefaultRuleSetLoader loader = new DefaultRuleSetLoader(new AntlrRuleSetParser(), new RuleSetCompiler(n -> pricing));
        LoadResult result = loader.loadWithReport(loader.readClasspath("examples/pricing-rules.dsl"));
        assertTrue(result.report().diagnostics().isEmpty(), result.report().format());
        assertEquals(5, result.tests().size());
        assertTrue(result.testsPassed());

        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(result.ruleSet());
        new RuleEngine(registry).execute(RuleContext.from(Map.of(
                "customerTier", "GOLD", "voucherPrice", new BigDecimal("2100"), "ordersCount", 7,
                "hotDeal", false, "daysBeforeStart", 40, "tourType", "FAMILY")));
        assertEquals(List.of(new PricingActions.Discount(10, "LOYALTY")), pricing.discounts());
        assertEquals(List.of("KIDS_FREE"), pricing.bonuses());
        assertEquals(0, new BigDecimal("2100").compareTo(pricing.flaggedPrice()));
    }

    @Test
    void demoRunsWithoutErrors() {
        assertDoesNotThrow(() -> PricingExample.main(new String[0]));
    }
}
