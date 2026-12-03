package dev.kyut.dsl;

import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.expr.Explanation;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.ExpressionEvaluator;
import dev.kyut.dsl.expr.ExpressionException;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExpressionLanguageTest {
    record Customer(String tier, int age) {
    }

    private static Expr condition(String text) {
        RuleSetNode node = new AntlrRuleSetParser().parse("rule R when " + text + "\nthen a.b()");
        return node.rules().get(0).condition();
    }

    private static final Map<String, Object> CTX = new HashMap<>();

    static {
        CTX.put("amount", 1500);
        CTX.put("price", new BigDecimal("999.50"));
        CTX.put("vip", true);
        CTX.put("title", "urgent: fix prod");
        CTX.put("status", "ACTIVE");
        CTX.put("tags", List.of("a", "b"));
        CTX.put("customer", new Customer("GOLD", 30));
        CTX.put("order", Map.of("total", 250L, "items", List.of(1, 2, 3)));
        CTX.put("missing", null);
    }

    @ParameterizedTest(name = "{0} => {1}")
    @CsvSource(delimiter = '|', value = {
            "#amount > 1000 and #vip                              | true",
            "#amount > 1000 && !#vip                              | false",
            "(#amount > 2000 or #vip) and #amount < 2000          | true",
            "not #amount > 2000                                   | true",
            "not (#amount > 1000 and #vip)                        | false",
            "#amount * 2 - 1000 == 2000                           | true",
            "#amount % 7 == 2                                     | true",
            "#price < 1000 and #price >= 999.5                    | true",
            "#price == 999.5                                      | true",
            "#amount == 1500.0                                    | true",
            "#status in [\"ACTIVE\", \"PENDING\"]                 | true",
            "#status not in [\"ACTIVE\", \"PENDING\"]             | false",
            "#status == ACTIVE                                    | true",
            "#title.toUpperCase().startsWith(\"URGENT\")          | true",
            "#title.length() > 5 and #title.contains(\"prod\")    | true",
            "#tags.size() == 2 and #tags.contains(\"b\")          | true",
            "#customer.tier == \"GOLD\" and #customer.age >= 18   | true",
            "#order.total > 200 and #order.items.size() == 3      | true",
            "#missing > 5                                         | false",
            "#missing == null                                     | true",
            "#missing.name.toUpperCase() == null                  | true",
            "#undefinedVariable != null                           | false",
            "-#amount < 0                                         | true",
            "'single quoted' == \"single quoted\"                 | true",
            "#amount > 1000 // trailing comment                   | true",
    })
    void evaluatesConditions(String text, boolean expected) {
        assertEquals(expected, ExpressionEvaluator.test(condition(text), CTX), text);
    }

    @Test
    void precedenceOfAndOverOr() {
        // true or (false and false) = true; (true or false) and false = false
        assertTrue(ExpressionEvaluator.test(condition("true or false and false"), Map.of()));
    }

    @Test
    void forbiddenMethodsAreRejectedAtRuntime() {
        ExpressionException e = assertThrows(ExpressionException.class,
                () -> ExpressionEvaluator.test(condition("#title.getClass() == null"), CTX));
        assertTrue(e.getMessage().contains("not allowed"));
    }

    @Test
    void nonBooleanConditionIsAnError() {
        assertThrows(ExpressionException.class, () -> ExpressionEvaluator.test(condition("#amount + 1"), CTX));
    }

    @Test
    void explanationShowsEverySubCondition() {
        Explanation e = ExpressionEvaluator.explain(condition("#vip and #amount > 2000"), CTX);
        assertFalse(e.isTrue());
        assertEquals(2, e.children().size());
        assertEquals(Explanation.Status.TRUE, e.children().get(0).status());
        assertEquals(Explanation.Status.FALSE, e.children().get(1).status());
        assertTrue(e.render().contains("1500 > 2000"), e.render());
    }

    @Test
    void shortCircuitIsVisibleInExplanation() {
        Explanation e = ExpressionEvaluator.explain(condition("#amount > 2000 and #vip"), CTX);
        assertEquals(Explanation.Status.NOT_EVALUATED, e.children().get(1).status());
    }

    @Test
    void renderedConditionCanBeParsedAgain() {
        Expr original = condition("(#a > 1 or not #b) and #c in [1, 2] and #d.e.trim() != \"x\"");
        Expr reparsed = condition(original.render());
        assertEquals(original, reparsed);
    }
}
