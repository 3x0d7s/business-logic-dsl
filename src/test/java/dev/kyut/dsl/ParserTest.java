package dev.kyut.dsl;

import dev.kyut.dsl.ast.RuleNode;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.DslSyntaxException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ParserTest {
    private final AntlrRuleSetParser parser = new AntlrRuleSetParser();

    @Test
    void parsesAllV2Constructs() {
        RuleSetNode node = parser.parse("""
                context { amount: number, vip: boolean, title: string }

                /* block comment */
                rule Big priority 10 description "large orders"
                when #amount > 1000
                then billing.flag(#amount, "BIG") audit.log("big")
                then audit.log(#amount * 2)
                stop

                rule Negative priority -5
                when #amount < 0
                then audit.log("negative")

                test T1 given amount = 1500, vip = true expect Big
                test T2 given amount = -3 expect Negative
                test T3 given amount = 10 expect none
                """);
        assertEquals(List.of("amount", "vip", "title"), node.schema().fields().stream().map(f -> f.name()).toList());
        RuleNode big = node.rules().get(0);
        assertEquals(10, big.priority());
        assertEquals("large orders", big.description());
        assertTrue(big.stop());
        assertEquals(3, big.actions().size());
        assertEquals(-5, node.rules().get(1).priority());
        assertEquals(3, node.tests().size());
        assertEquals(-3L, node.tests().get(1).given().get("amount"));
        assertEquals(List.of(), node.tests().get(2).expectedRules());
    }

    @Test
    void reportsAllSyntaxErrorsWithPositions() {
        DslSyntaxException e = assertThrows(DslSyntaxException.class, () -> parser.parse("""
                rule A
                when #amount > > 5
                then x.y()

                rule B
                when #a == 1
                then x.y(
                """));
        assertTrue(e.diagnostics().size() >= 2, e.getMessage());
        assertEquals(2, e.diagnostics().get(0).position().line());
        assertTrue(e.getMessage().contains("SYNTAX"));
    }

    @Test
    void ruleWithoutThenIsASyntaxErrorNotASilentRecovery() {
        assertThrows(DslSyntaxException.class, () -> parser.parse("rule A when (#a > 1) or #b"));
    }

    @Test
    void softKeywordsCanBeUsedAsNames() {
        RuleSetNode node = parser.parse("rule test when #context == 1 and #priority > 2 then stop.none(#given)");
        assertEquals("stop", node.rules().get(0).actions().get(0).beanName());
    }

    @Test
    void parsesV1RuleFilesOfTravelAgencyAndOrdo() throws Exception {
        for (String file : List.of("compat/travel-rules.dsl", "compat/ordo-rules.dsl")) {
            try (var in = getClass().getClassLoader().getResourceAsStream(file)) {
                String source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                RuleSetNode node = parser.parse(source);
                assertFalse(node.rules().isEmpty(), file);
            }
        }
    }

    @Test
    void parsesStringEscapes() {
        RuleSetNode node = parser.parse("rule A when #s == \"say \\\"hi\\\"\" then x.y()");
        var lit = (dev.kyut.dsl.expr.Expr.Binary) node.rules().get(0).condition();
        assertEquals(Map.of("v", "say \"hi\""), Map.of("v", ((dev.kyut.dsl.expr.Expr.Literal) lit.right()).value()));
    }
}
