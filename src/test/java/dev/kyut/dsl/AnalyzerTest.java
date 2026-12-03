package dev.kyut.dsl;

import dev.kyut.dsl.analysis.AnalysisReport;
import dev.kyut.dsl.analysis.Diagnostic;
import dev.kyut.dsl.analysis.Severity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static dev.kyut.dsl.TestSupport.analyze;
import static org.junit.jupiter.api.Assertions.*;

class AnalyzerTest {

    public static class Pricing {
        public void applyDiscount(int percent, String reason) {
        }

        public void flag(BigDecimal price) {
        }
    }

    private static List<String> codes(AnalysisReport r) {
        return r.diagnostics().stream().map(Diagnostic::code).toList();
    }

    // ------------------------------------------------------------------ logic

    @Test
    void detectsContradictoryCondition() {
        AnalysisReport r = analyze("rule R when #a > 10 and #a < 5 then x.y()");
        assertEquals(List.of("DEAD_RULE"), codes(r));
    }

    @Test
    void detectsContradictionsAcrossEqualitiesSetsAndNull() {
        assertFalse(analyze("rule R when #s == \"A\" and #s == \"B\" then x.y()").byCode("DEAD_RULE").isEmpty());
        assertFalse(analyze("rule R when #s in [\"A\", \"B\"] and #s not in [\"A\", \"B\"] then x.y()").byCode("DEAD_RULE").isEmpty());
        assertFalse(analyze("rule R when #a == null and #a > 1 then x.y()").byCode("DEAD_RULE").isEmpty());
        assertFalse(analyze("rule R when #vip and not #vip then x.y()").byCode("DEAD_RULE").isEmpty());
        assertFalse(analyze("rule R when #a >= 5 and #a <= 5 and #a != 5 then x.y()").byCode("DEAD_RULE").isEmpty());
        assertFalse(analyze("rule R when #t.startsWith(\"X\") and not #t.startsWith(\"X\") then x.y()").byCode("DEAD_RULE").isEmpty());
    }

    @Test
    void satisfiableConditionsAreNotReportedAsDead() {
        assertTrue(analyze("rule R when #a >= 5 and #a <= 5 then x.y()").diagnostics().isEmpty());
        assertTrue(analyze("rule R when (#a > 10 and #a < 5) or #b then x.y()").diagnostics().isEmpty());
        assertTrue(analyze("rule R when not (#a > 10) and #a > 20 then x.y()").byCode("DEAD_RULE").size() == 1);
        assertTrue(analyze("rule R when #t.contains(\"x\") and #t.contains(\"y\") then x.y()").diagnostics().isEmpty());
    }

    @Test
    void detectsRuleShadowedByHigherPriorityStopRule() {
        AnalysisReport r = analyze("""
                rule General priority 10 when #amount > 100 then p.apply(5) stop
                rule Specific when #amount > 500 and #vip then p.apply(20)
                """);
        Diagnostic d = r.byCode("UNREACHABLE_RULE").get(0);
        assertEquals("Specific", d.ruleName());
        assertEquals(Map.of("amount", 501L, "vip", true), d.witness());
    }

    @Test
    void shadowingNeedsFullCoverageAndStop() {
        // only partially covered
        assertTrue(analyze("""
                rule General priority 10 when #amount > 100 then p.apply(5) stop
                rule Other when #amount > 50 then p.other()
                """).byCode("UNREACHABLE_RULE").isEmpty());
        // covered, but no stop: both fire
        assertTrue(analyze("""
                rule General priority 10 when #amount > 100 then p.apply(5)
                rule Specific when #amount > 500 then p.other()
                """).byCode("UNREACHABLE_RULE").isEmpty());
        // union of two stop rules covers the third
        assertFalse(analyze("""
                rule Low priority 10 when #amount <= 100 then p.a() stop
                rule High priority 10 when #amount > 100 then p.b() stop
                rule Any when #amount != null then p.c()
                """).byCode("UNREACHABLE_RULE").isEmpty());
    }

    @Test
    void detectsConflictWithConfirmedCounterExample() {
        AnalysisReport r = analyze("""
                rule Vip when #tier == "VIP" and #price >= 1000 then pricing.applyDiscount(15, "VIP")
                rule Loyal when #orders >= 5 then pricing.applyDiscount(10, "LOYALTY")
                """);
        Diagnostic d = r.byCode("CONFLICT").get(0);
        assertEquals(Severity.WARNING, d.severity());
        assertEquals(Map.of("orders", 5L, "price", 1000L, "tier", "VIP"), d.witness());
        assertTrue(d.message().contains("both rules fire"));
    }

    @Test
    void disjointOrStopResolvedRulesDoNotConflict() {
        assertTrue(analyze("""
                rule A when #tier == "VIP" then pricing.applyDiscount(15, "VIP")
                rule B when #tier == "GOLD" then pricing.applyDiscount(10, "GOLD")
                """).byCode("CONFLICT").isEmpty());
        assertTrue(analyze("""
                rule A priority 1 when #price > 100 then pricing.applyDiscount(15, "A") stop
                rule B when #price > 50 then pricing.applyDiscount(10, "B")
                """).byCode("CONFLICT").isEmpty());
        assertTrue(analyze("""
                rule A when #price > 100 then pricing.applyDiscount(10, "X")
                rule B when #price > 50 then pricing.applyDiscount(10, "X")
                """).byCode("CONFLICT").isEmpty());
    }

    @Test
    void checksDecisionsAgainstSchemaAndFindsConflictingDecisions() {
        AnalysisReport r = analyze("""
                context { attempts: number, blockMinutes: number, vip: boolean }
                rule A when #attempts >= 3 then set #blockMinutes = 5
                rule B when #attempts >= 5 and not #vip then set #blockMinutes = 30
                rule C when #attempts >= 10 then set #blockMinuts = 60
                rule D when #attempts >= 20 then set #blockMinutes = "forever"
                """);
        assertEquals(List.of("UNKNOWN_VARIABLE", "TYPE_MISMATCH"), r.errors().stream().map(Diagnostic::code).toList());
        Diagnostic conflict = r.byCode("CONFLICT").stream().filter(d -> d.ruleName().equals("B")).findFirst().orElseThrow();
        assertEquals(Map.of("attempts", 5L, "vip", false), conflict.witness());
    }

    @Test
    void detectsDuplicateRules() {
        AnalysisReport r = analyze("""
                rule A when #a > 1 then x.y(1)
                rule B when #a > 1 then x.y(1)
                """);
        assertEquals(List.of("DUPLICATE_RULE"), codes(r));
    }

    // ------------------------------------------------------------------ types

    @Test
    void typeChecksAgainstContextSchema() {
        AnalysisReport r = analyze("""
                context { amount: number, tier: string, vip: boolean, unused: number }
                rule A when #amount > "100" then x.y()
                rule B when #tier + 1 then x.y()
                rule C when #amout > 100 then x.y()
                rule D when #vip == 1 then x.y()
                rule E when #tier.size() > 1 then x.y()
                rule F when #amount.toUpperCase() == "X" then x.y()
                """);
        assertEquals(List.of("TYPE_MISMATCH", "CONDITION_NOT_BOOLEAN", "UNKNOWN_VARIABLE", "TYPE_MISMATCH",
                        "METHOD_NOT_ALLOWED", "METHOD_NOT_ALLOWED", "UNUSED_VARIABLE"),
                codes(r));
        assertTrue(r.byCode("UNKNOWN_VARIABLE").get(0).message().contains("did you mean '#amount'"));
    }

    @Test
    void reportsUnknownSchemaTypesAndBadTestData() {
        AnalysisReport r = analyze("""
                context { amount: money }
                rule A when #amount > 1 then x.y()
                test T given amount = "x", other = 1 expect Missing
                """);
        assertTrue(codes(r).containsAll(List.of("UNKNOWN_TYPE", "UNKNOWN_VARIABLE", "UNKNOWN_RULE_IN_TEST")), codes(r).toString());
    }

    // ------------------------------------------------------------------ actions

    @Test
    void verifiesActionBindingsAtLoadTime() {
        AnalysisReport r = analyze("""
                context { price: number, reason: string }
                rule A when #price > 1 then pricing.applyDiscont(10, "X")
                rule B when #price > 1 then pricing.applyDiscount(10)
                rule C when #price > 1 then pricing.applyDiscount(#reason, #price)
                rule D when #price > 1 then billing.charge(#price)
                rule E when #price > 1 then pricing.applyDiscount(10, "OK") pricing.flag(#price)
                """, Map.of("pricing", new Pricing()));
        assertEquals(List.of("UNKNOWN_METHOD", "ACTION_ARITY", "ACTION_ARGUMENT_TYPE", "UNKNOWN_BEAN"),
                r.errors().stream().map(Diagnostic::code).toList());
        assertTrue(r.errors().get(0).message().contains("did you mean 'applyDiscount'"));
    }

    // ------------------------------------------------------------------ real projects

    @Test
    void existingProjectRuleFilesHaveNoErrors() throws Exception {
        for (String file : List.of("compat/travel-rules.dsl", "compat/ordo-rules.dsl")) {
            try (var in = getClass().getClassLoader().getResourceAsStream(file)) {
                AnalysisReport r = analyze(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                assertFalse(r.hasErrors(), file + "\n" + r.format());
            }
        }
    }

    @Test
    void draftPricingPolicyHasExactlyThePlantedDefects() throws Exception {
        try (var in = getClass().getClassLoader().getResourceAsStream("examples/pricing-rules-with-defects.dsl")) {
            AnalysisReport r = analyze(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(List.of("CONFLICT", "UNREACHABLE_RULE", "DEAD_RULE"), codes(r));
            assertEquals(List.of("LoyalCustomerDiscount", "LastMinuteDeal", "FamilyTourBonus"),
                    r.diagnostics().stream().map(Diagnostic::ruleName).toList());
        }
    }
}
