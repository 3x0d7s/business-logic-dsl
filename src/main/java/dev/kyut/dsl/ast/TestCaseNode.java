package dev.kyut.dsl.ast;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Executable specification embedded in the DSL:
 * {@code test BigVipOrder given amount = 1500, vip = true expect VipDiscount with discount = 15}.
 * The expected list is the exact set of rules that must fire ({@code none} = empty set);
 * {@code expectedValues} are context values that must hold after execution (decisions made with {@code set}).
 */
public record TestCaseNode(String name, Map<String, Object> given, List<String> expectedRules,
                           Map<String, Object> expectedValues, SourcePosition position) {
    public TestCaseNode {
        given = Collections.unmodifiableMap(new LinkedHashMap<>(given));
        expectedRules = List.copyOf(expectedRules);
        expectedValues = Collections.unmodifiableMap(new LinkedHashMap<>(expectedValues));
    }

    public TestCaseNode(String name, Map<String, Object> given, List<String> expectedRules, SourcePosition position) {
        this(name, given, expectedRules, Map.of(), position);
    }
}
