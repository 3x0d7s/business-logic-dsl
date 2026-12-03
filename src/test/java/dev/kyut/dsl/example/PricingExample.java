package dev.kyut.dsl.example;

import dev.kyut.dsl.analysis.AnalysisReport;
import dev.kyut.dsl.analysis.RuleSetAnalyzer;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.engine.RuleEngineReport;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.loader.LoadResult;
import dev.kyut.dsl.loader.RuleSetManager;
import dev.kyut.dsl.loader.RuleSetValidationException;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.VersionedRuleRegistry;

import java.math.BigDecimal;
import java.util.Map;

/**
 * End-to-end demonstration (suitable for the thesis defense):
 * <ol>
 *   <li>the draft policy is analysed: dead, unreachable and conflicting rules are found;</li>
 *   <li>the fixed policy passes analysis and its embedded tests and is activated;</li>
 *   <li>an order is priced, and the engine explains why each rule fired or not;</li>
 *   <li>a "what-if" simulation runs without side effects;</li>
 *   <li>a broken update is rejected and the previous version stays active; rollback is shown.</li>
 * </ol>
 * Run: {@code mvn -q test-compile exec:java -Dexec.mainClass=dev.kyut.dsl.example.PricingExample -Dexec.classpathScope=test}
 */
public final class PricingExample {
    private PricingExample() {
    }

    public static void main(String[] args) {
        PricingActions pricing = new PricingActions();
        RuleSetCompiler compiler = new RuleSetCompiler(name -> switch (name) {
            case "pricing" -> pricing;
            default -> throw new IllegalArgumentException("No bean " + name);
        });
        DefaultRuleSetLoader loader = new DefaultRuleSetLoader(new AntlrRuleSetParser(), compiler);
        VersionedRuleRegistry registry = new VersionedRuleRegistry();
        RuleSetManager manager = new RuleSetManager(loader, registry);
        RuleEngine engine = new RuleEngine(registry);

        section("1. Static analysis of the draft policy");
        String draft = loader.readClasspath("examples/pricing-rules-with-defects.dsl");
        AnalysisReport draftReport = new RuleSetAnalyzer(compiler.beanResolver()).analyze(new AntlrRuleSetParser().parse(draft));
        System.out.println(draftReport.format());

        section("2. Load the fixed policy (analysis + embedded tests)");
        String fixed = loader.readClasspath("examples/pricing-rules.dsl");
        LoadResult checked = manager.check(fixed);
        System.out.println(checked.report().format());
        checked.tests().forEach(t -> System.out.println(t.format()));
        manager.loadAndReplace(fixed);
        System.out.println("Active version: " + registry.currentVersion().version()
                + ", rules: " + registry.currentVersion().ruleCount());

        section("3. Price an order and explain the decision");
        RuleContext order = RuleContext.from(Map.of(
                "customerTier", "VIP", "voucherPrice", new BigDecimal("1800.00"), "ordersCount", 6,
                "hotDeal", false, "daysBeforeStart", 30, "tourType", "SAFARI"));
        RuleEngineReport report = engine.explain(order);
        System.out.println(report.format());
        System.out.println("Discounts applied: " + pricing.discounts() + ", flagged price: " + pricing.flaggedPrice());

        section("4. What-if simulation (no actions executed)");
        int before = pricing.discounts().size();
        RuleEngineReport whatIf = engine.simulate(RuleContext.from(Map.of(
                "customerTier", "GOLD", "voucherPrice", 2100, "ordersCount", 7,
                "hotDeal", true, "daysBeforeStart", 5, "tourType", "FAMILY")));
        System.out.println("Would fire: " + whatIf.firedRuleNames()
                + "; actions executed: " + (pricing.discounts().size() - before));

        section("5. Broken hot-reload is rejected, previous rules stay active");
        try {
            manager.loadAndReplace(fixed.replace("#voucherPrice >= 1000", "#voucherPrise >= 1000"));
        } catch (RuleSetValidationException e) {
            System.out.println(e.getMessage());
        }
        System.out.println("Still active: version " + registry.currentVersion().version());
    }

    private static void section(String title) {
        System.out.println("\n=== " + title + " ===");
    }
}
