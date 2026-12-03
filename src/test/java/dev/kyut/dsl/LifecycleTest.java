package dev.kyut.dsl;

import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.loader.RuleSetManager;
import dev.kyut.dsl.loader.RuleSetValidationException;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.VersionedRuleRegistry;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LifecycleTest {
    public static class Noop {
        public void run() {
        }
    }

    private final VersionedRuleRegistry registry = new VersionedRuleRegistry();
    private final RuleSetManager manager = new RuleSetManager(TestSupport.loader(Map.of("x", new Noop())), registry);

    @Test
    void invalidUpdateKeepsActiveRulesAndRollbackWorks() {
        manager.loadAndReplace("rule V1 when #a > 1 then x.run()");
        manager.loadAndReplace("rule V2 when #a > 2 then x.run()");
        assertEquals(2, registry.currentVersion().version());
        assertNotNull(registry.currentVersion().checksum());

        assertThrows(RuleSetValidationException.class, () -> manager.loadAndReplace("rule Broken when #a > then x.run()"));
        assertThrows(RuleSetValidationException.class, () -> manager.loadAndReplace("rule Bad when #a > 1 then x.missing()"));
        assertEquals("V2", registry.getRules().get(0).name());

        manager.rollback();
        assertEquals("V1", registry.getRules().get(0).name());
        assertEquals(1, registry.currentVersion().version());
    }

    @Test
    void failingEmbeddedTestBlocksActivation() {
        RuleSetValidationException e = assertThrows(RuleSetValidationException.class, () -> manager.loadAndReplace("""
                rule Big when #amount > 1000 then x.run()
                test Boundary given amount = 1000 expect Big
                """));
        assertTrue(e.getMessage().contains("FAIL Boundary"), e.getMessage());
        assertTrue(e.getMessage().contains("expected but did not fire: [Big]"), e.getMessage());
        assertTrue(registry.getRules().isEmpty());
    }

    @Test
    void embeddedTestsCheckDecisions() {
        var ok = manager.check("""
                rule Lock when #attempts >= 3 then set #blockMinutes = 5
                test Third given attempts = 3 expect Lock with blockMinutes = 5
                test Second given attempts = 2 expect none with blockMinutes = null
                """);
        assertTrue(ok.testsPassed());
        RuleSetValidationException e = assertThrows(RuleSetValidationException.class, () -> manager.check("""
                rule Lock when #attempts >= 3 then set #blockMinutes = 5
                test Third given attempts = 3 expect Lock with blockMinutes = 10
                """));
        assertTrue(e.getMessage().contains("#blockMinutes: expected 10 but was 5"), e.getMessage());
    }

    @Test
    void strictPolicyRejectsWarnings() {
        DefaultRuleSetLoader strict = new DefaultRuleSetLoader(new AntlrRuleSetParser(),
                new RuleSetCompiler(TestSupport.resolver(Map.of("x", new Noop()))),
                new dev.kyut.dsl.loader.DefaultRuleSetValidator(), getClass().getClassLoader(),
                new dev.kyut.dsl.analysis.RuleSetAnalyzer(), new DefaultRuleSetLoader.LoaderPolicy(true, true));
        assertThrows(RuleSetValidationException.class, () -> strict.load("rule Dead when #a > 1 and #a < 0 then x.run()"));
    }

    @Test
    void checkValidatesWithoutActivation() {
        var result = manager.check("rule A when #a > 1 then x.run() test T given a = 2 expect A");
        assertTrue(result.testsPassed());
        assertTrue(registry.getRules().isEmpty());
    }
}
