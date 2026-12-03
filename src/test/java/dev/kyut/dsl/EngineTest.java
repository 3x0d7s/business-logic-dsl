package dev.kyut.dsl;

import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.ExecutionOptions;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.engine.RuleEngineReport;
import dev.kyut.dsl.engine.RuleExecutionException;
import dev.kyut.dsl.engine.RuleExecutionResult.Status;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EngineTest {
    public enum Level { LOW, HIGH }

    public static class Recorder {
        final List<String> calls = new ArrayList<>();

        public void hit(String name) {
            calls.add(name);
        }

        public void typed(int count, long total, BigDecimal price, double ratio, Level level) {
            calls.add(count + "|" + total + "|" + price.toPlainString() + "|" + ratio + "|" + level);
        }

        public void boom() {
            throw new IllegalStateException("downstream service unavailable");
        }
    }

    private final Recorder rec = new Recorder();

    private RuleEngine engine(String dsl) {
        RuleSet rules = TestSupport.loader(Map.of("r", rec)).load(dsl);
        return TestSupport.engine(rules);
    }

    @Test
    void executesInPriorityOrderAndHonoursStop() {
        RuleEngine engine = engine("""
                rule Low when #a > 0 then r.hit("Low")
                rule High priority 10 when #a > 0 then r.hit("High")
                rule Stopper priority 5 when #a > 100 then r.hit("Stopper") stop
                """);
        engine.execute(new RuleContext().put("a", 1));
        assertEquals(List.of("High", "Low"), rec.calls);

        rec.calls.clear();
        RuleEngineReport report = engine.execute(new RuleContext().put("a", 500));
        assertEquals(List.of("High", "Stopper"), rec.calls);
        assertEquals(Status.SKIPPED, report.result("Low").status());
    }

    @Test
    void firstMatchStrategy() {
        RuleEngine engine = engine("""
                rule A priority 2 when #a > 0 then r.hit("A")
                rule B priority 1 when #a > 0 then r.hit("B")
                """);
        engine.execute(new RuleContext().put("a", 1),
                ExecutionOptions.defaults().withStrategy(ExecutionOptions.Strategy.FIRST_MATCH));
        assertEquals(List.of("A"), rec.calls);
    }

    @Test
    void failingRuleIsIsolated() {
        RuleEngine engine = engine("""
                rule Broken priority 2 when #a > 0 then r.boom()
                rule BadCondition priority 1 when #s.substring(10) == "x" then r.hit("never")
                rule Fine when #a > 0 then r.hit("Fine")
                """);
        RuleEngineReport report = engine.execute(new RuleContext().put("a", 1).put("s", "abc"));
        assertEquals(List.of("Fine"), rec.calls);
        assertEquals(2, report.failures().size());
        assertTrue(report.result("Broken").error().contains("downstream service unavailable"));
    }

    @Test
    void failFastPropagatesTheFailure() {
        RuleEngine engine = engine("rule Broken when #a > 0 then r.boom()");
        RuleExecutionException e = assertThrows(RuleExecutionException.class, () -> engine.execute(
                new RuleContext().put("a", 1),
                ExecutionOptions.defaults().withFailurePolicy(ExecutionOptions.FailurePolicy.FAIL_FAST)));
        assertEquals("Broken", e.ruleName());
    }

    public static class RuleViolation extends RuntimeException {
        public RuleViolation(String message) {
            super(message);
        }
    }

    public static class Policy {
        public void reject(String reason) {
            throw new RuleViolation(reason);
        }
    }

    @Test
    void guardModeRethrowsTheDomainExceptionUnchanged() {
        RuleSet rules = TestSupport.loader(Map.of("r", rec, "policy", new Policy())).load("""
                rule Inactive priority 10 when not #active then policy.reject("User is not active")
                rule Audit when true then r.hit("audit")
                """);
        RuleEngine engine = TestSupport.engine(rules);
        RuleViolation e = assertThrows(RuleViolation.class, () -> engine.enforce(new RuleContext().put("active", false)));
        assertEquals("User is not active", e.getMessage());
        assertTrue(rec.calls.isEmpty(), "evaluation stops at the violation");

        assertEquals(List.of("Audit"), engine.enforce(new RuleContext().put("active", true)).firedRuleNames());
    }

    @Test
    void decisionsAreWrittenToTheContextAlsoInDryRun() {
        RuleEngine engine = engine("""
                rule Lock when #failedAttempts >= 3 then set #blockMinutes = #failedAttempts * 5 r.hit("lock")
                rule Default priority -1 when #blockMinutes == null then set blockMinutes = 0
                """);
        RuleContext ctx = new RuleContext().put("failedAttempts", 4);
        engine.execute(ctx);
        assertEquals(20L, ctx.get("blockMinutes"));
        assertEquals(List.of("lock"), rec.calls);

        RuleContext dry = new RuleContext().put("failedAttempts", 1);
        engine.simulate(dry);
        assertEquals(0L, dry.get("blockMinutes"));
    }

    @Test
    void simulationDoesNotExecuteActionsButExplains() {
        RuleEngine engine = engine("rule A when #a > 0 and #b == \"x\" then r.hit(\"A\")");
        RuleEngineReport report = engine.simulate(new RuleContext().put("a", 5).put("b", "x"));
        assertTrue(rec.calls.isEmpty());
        assertEquals(List.of("A"), report.firedRuleNames());
        assertNotNull(report.result("A").explanation());
        assertTrue(report.format().contains("[dry run]"));
    }

    @Test
    void argumentsAreExpressionsAndAreCoercedToParameterTypes() {
        RuleEngine engine = engine("""
                rule T when true then r.typed(#n, #n * 1000000000, #price * 0.9, 0.5, "HIGH")
                """);
        engine.execute(new RuleContext().put("n", 3).put("price", new BigDecimal("100")));
        assertEquals(List.of("3|3000000000|90|0.5|HIGH"), rec.calls);
    }

    @Test
    void explainShowsWhyARuleDidNotFire() {
        RuleEngine engine = engine("rule Vip when #tier == \"VIP\" and #amount > 1000 then r.hit(\"Vip\")");
        String text = engine.explain(new RuleContext().put("tier", "GOLD").put("amount", 5000)).format();
        assertTrue(text.contains("NOT_MATCHED Vip"), text);
        assertTrue(text.contains("\"GOLD\" == \"VIP\""), text);
    }

    @Test
    void v1CompatibleBehaviourOfTravelAgencyRules() throws Exception {
        String source;
        try (var in = getClass().getClassLoader().getResourceAsStream("compat/travel-rules.dsl")) {
            source = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        TravelActions actions = new TravelActions();
        RuleEngine engine = TestSupport.engine(TestSupport.loader(Map.of("ruleActions", actions)).load(source));
        RuleEngineReport report = engine.execute(new RuleContext()
                .put("eventType", "VOUCHER_ORDERED").put("voucherId", "v1").put("userId", "u1")
                .put("voucherPrice", new BigDecimal("1999.99")).put("highValueOrder", true));
        assertEquals(List.of("VoucherOrderedAuditRule", "VoucherOrderedHighValueRule"), report.firedRuleNames());
        assertEquals(List.of("ordered v1 1999.99", "flag v1 1999.99"), actions.log);
    }

    /** Same signatures as com.epam.finaltask.dsl.RuleActions. */
    public static class TravelActions {
        final List<String> log = new ArrayList<>();

        public void logVoucherOrdered(String voucherId, String userId, Number voucherPrice) {
            log.add("ordered " + voucherId + " " + voucherPrice);
        }

        public void flagHighValueOrder(String voucherId, String userId, Number voucherPrice) {
            log.add("flag " + voucherId + " " + voucherPrice);
        }

        public void logVoucherStatusChanged(String voucherId, String previousStatus, String newStatus) {
        }

        public void logRefundIssued(String voucherId, String userId, Number refundAmount) {
        }

        public void logUserAccountStatusChanged(String userId, Boolean previousActive, Boolean newActive) {
        }
    }
}
