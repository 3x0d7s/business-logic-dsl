package dev.kyut.dsl.testing;

import dev.kyut.dsl.engine.RuleEngineReport;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.ExpressionEvaluator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * @param expectedValues context values the test expects after execution ({@code with x = ...})
 * @param actualValues   the corresponding values actually found in the context
 */
public record TestCaseResult(String name, Set<String> expected, Set<String> actual, RuleEngineReport report,
                             Map<String, Object> expectedValues, Map<String, Object> actualValues) {
    public TestCaseResult {
        expected = new TreeSet<>(expected);
        actual = new TreeSet<>(actual);
        expectedValues = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(expectedValues));
        actualValues = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(actualValues));
    }

    public TestCaseResult(String name, Set<String> expected, Set<String> actual, RuleEngineReport report) {
        this(name, expected, actual, report, Map.of(), Map.of());
    }

    public boolean valuesMatch() {
        return expectedValues.entrySet().stream()
                .allMatch(e -> ExpressionEvaluator.valuesEqual(e.getValue(), actualValues.get(e.getKey())));
    }

    public boolean passed() {
        return expected.equals(actual) && report.failures().isEmpty() && valuesMatch();
    }

    public String format() {
        if (passed()) {
            return "PASS " + name;
        }
        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(actual);
        Set<String> unexpected = new TreeSet<>(actual);
        unexpected.removeAll(expected);
        StringBuilder sb = new StringBuilder("FAIL " + name);
        if (!missing.isEmpty()) sb.append("\n     expected but did not fire: ").append(missing);
        if (!unexpected.isEmpty()) sb.append("\n     fired but not expected: ").append(unexpected);
        expectedValues.forEach((k, v) -> {
            Object actualValue = actualValues.get(k);
            if (!ExpressionEvaluator.valuesEqual(v, actualValue)) {
                sb.append("\n     #").append(k).append(": expected ").append(Expr.literal(v).render())
                        .append(" but was ").append(Expr.literal(actualValue).render());
            }
        });
        List<String> errors = report.failures().stream().map(f -> f.ruleName() + ": " + f.error()).toList();
        if (!errors.isEmpty()) sb.append("\n     errors: ").append(errors);
        sb.append("\n").append(report.format().indent(5).stripTrailing());
        return sb.toString();
    }
}
