package dev.kyut.dsl.analysis;

import dev.kyut.dsl.action.BeanResolver;
import dev.kyut.dsl.analysis.logic.Box;
import dev.kyut.dsl.analysis.logic.DnfConverter;
import dev.kyut.dsl.analysis.logic.DnfConverter.Dnf;
import dev.kyut.dsl.ast.ActionNode;
import dev.kyut.dsl.ast.ContextSchema;
import dev.kyut.dsl.ast.RuleNode;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.ast.TestCaseNode;
import dev.kyut.dsl.expr.Expr;
import dev.kyut.dsl.expr.ExpressionEvaluator;
import dev.kyut.dsl.expr.ValueType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Static analyzer of a rule set. Runs before activation and reports:
 * <table>
 *   <tr><th>Code</th><th>Severity</th><th>Meaning</th></tr>
 *   <tr><td>DUPLICATE_NAME</td><td>error</td><td>two rules with the same name</td></tr>
 *   <tr><td>UNKNOWN_VARIABLE, TYPE_MISMATCH, CONDITION_NOT_BOOLEAN, METHOD_NOT_ALLOWED, ...</td><td>error</td><td>type checking against the {@code context} schema</td></tr>
 *   <tr><td>UNKNOWN_BEAN, UNKNOWN_METHOD, ACTION_ARITY, ACTION_ARGUMENT_TYPE</td><td>error</td><td>action binding (needs a {@link BeanResolver})</td></tr>
 *   <tr><td>DEAD_RULE</td><td>warning</td><td>the condition is unsatisfiable</td></tr>
 *   <tr><td>UNREACHABLE_RULE</td><td>warning</td><td>a higher-priority rule with {@code stop} always fires first</td></tr>
 *   <tr><td>CONFLICT</td><td>warning</td><td>two rules can fire for the same context and call the same action with different
 *   arguments, or write different values to the same variable with {@code set}</td></tr>
 *   <tr><td>DUPLICATE_RULE</td><td>warning</td><td>identical condition and actions</td></tr>
 *   <tr><td>UNUSED_VARIABLE</td><td>info</td><td>declared but never used</td></tr>
 * </table>
 * Logical checks are based on abstract interpretation of conditions ({@link DnfConverter}). For each rule
 * the analyzer builds its <i>effective condition</i> — the own condition minus the conditions of all
 * higher-precedence rules declared with {@code stop} — which models the engine's conflict-resolution
 * strategy. DEAD_RULE and UNREACHABLE_RULE findings are sound (an over-approximation is proven empty, so there
 * are no false alarms); CONFLICT findings carry a concrete example context that is re-checked by actually
 * evaluating both effective conditions with the interpreter.
 */
public class RuleSetAnalyzer {
    private final BeanResolver beanResolver;

    /** Analyzer without action binding checks. */
    public RuleSetAnalyzer() {
        this(null);
    }

    /** @param beanResolver used to verify that actions refer to existing beans/methods; may be {@code null} */
    public RuleSetAnalyzer(BeanResolver beanResolver) {
        this.beanResolver = beanResolver;
    }

    public AnalysisReport analyze(RuleSetNode ruleSet) {
        List<Diagnostic> out = new ArrayList<>();
        structural(ruleSet, out);
        types(ruleSet, out);
        logic(ruleSet, out);
        return new AnalysisReport(out);
    }

    // ------------------------------------------------------------------ structural checks

    private void structural(RuleSetNode rs, List<Diagnostic> out) {
        Set<String> names = new HashSet<>();
        for (RuleNode rule : rs.rules()) {
            if (!names.add(rule.name())) {
                out.add(Diagnostic.of(Severity.ERROR, "DUPLICATE_NAME", rule.name(), rule.position(),
                        "rule name '%s' is used more than once".formatted(rule.name())));
            }
            if (rule.actions().isEmpty()) {
                out.add(Diagnostic.of(Severity.ERROR, "NO_ACTIONS", rule.name(), rule.position(), "rule has no actions"));
            }
        }
        Set<String> testNames = new HashSet<>();
        for (TestCaseNode test : rs.tests()) {
            if (!testNames.add(test.name())) {
                out.add(Diagnostic.of(Severity.ERROR, "DUPLICATE_TEST", null, test.position(),
                        "test name '%s' is used more than once".formatted(test.name())));
            }
            for (String expected : test.expectedRules()) {
                if (!names.contains(expected)) {
                    String hint = TypeChecker.closest(expected, names);
                    out.add(Diagnostic.of(Severity.ERROR, "UNKNOWN_RULE_IN_TEST", null, test.position(),
                            "test '%s' expects unknown rule '%s'%s".formatted(test.name(), expected,
                                    hint == null ? "" : " (did you mean '" + hint + "'?)")));
                }
            }
        }
    }

    // ------------------------------------------------------------------ type checks

    private void types(RuleSetNode rs, List<Diagnostic> out) {
        ContextSchema schema = rs.schema();
        for (ContextSchema.Field f : schema.fields()) {
            if (f.type().isEmpty()) {
                out.add(Diagnostic.of(Severity.ERROR, "UNKNOWN_TYPE", null, f.position(),
                        "unknown type '%s' for '%s' (use number, string, boolean, list, map or any)"
                                .formatted(f.typeName(), f.name())));
            }
        }
        Map<String, ValueType> types = schema.types();
        Set<String> used = new HashSet<>();
        TypeChecker checker = new TypeChecker(types, schema.isDeclared(), out, used);
        ActionChecker actions = beanResolver == null ? null : new ActionChecker(beanResolver);
        for (RuleNode rule : rs.rules()) {
            checker.checkCondition(rule.name(), rule.position(), rule.condition());
            for (ActionNode action : rule.actions()) {
                List<ValueType> argTypes = action.arguments().stream()
                        .map(arg -> checker.checkValue(rule.name(), action.position(), arg))
                        .toList();
                if (action.isAssignment()) {
                    checkAssignment(rule, action, argTypes.get(0), types, schema.isDeclared(), used, out);
                } else if (actions != null) {
                    actions.check(rule.name(), action, argTypes, out);
                }
            }
        }
        if (schema.isDeclared()) {
            for (TestCaseNode test : rs.tests()) {
                java.util.Map<String, Object> all = new java.util.LinkedHashMap<>(test.given());
                all.putAll(test.expectedValues());
                all.forEach((name, value) -> {
                    ValueType declared = types.get(name);
                    if (declared == null) {
                        out.add(Diagnostic.of(Severity.ERROR, "UNKNOWN_VARIABLE", null, test.position(),
                                "test '%s' sets undeclared variable '%s'".formatted(test.name(), name)));
                    } else if (!declared.comparableWith(ValueType.of(value))) {
                        out.add(Diagnostic.of(Severity.ERROR, "TYPE_MISMATCH", null, test.position(),
                                "test '%s': '%s' must be %s but is %s".formatted(test.name(), name,
                                        declared.display(), ValueType.of(value).display())));
                    }
                });
            }
            for (ContextSchema.Field f : schema.fields()) {
                if (!used.contains(f.name())) {
                    out.add(Diagnostic.of(Severity.INFO, "UNUSED_VARIABLE", null, f.position(),
                            "context variable '%s' is declared but never used".formatted(f.name())));
                }
            }
        }
    }

    private static void checkAssignment(RuleNode rule, ActionNode action, ValueType valueType,
                                        Map<String, ValueType> types, boolean schemaDeclared,
                                        Set<String> used, List<Diagnostic> out) {
        String variable = action.assignTo();
        used.add(variable);
        ValueType declared = types.get(variable);
        if (declared == null) {
            if (schemaDeclared) {
                String hint = TypeChecker.closest(variable, types.keySet());
                out.add(Diagnostic.of(Severity.ERROR, "UNKNOWN_VARIABLE", rule.name(), action.position(),
                        "'set' writes undeclared variable '#%s'%s".formatted(variable,
                                hint == null ? "" : " (did you mean '#" + hint + "'?)")));
            }
            return;
        }
        if (!declared.comparableWith(valueType)) {
            out.add(Diagnostic.of(Severity.ERROR, "TYPE_MISMATCH", rule.name(), action.position(),
                    "'%s' assigns %s to '#%s' declared as %s".formatted(action.render(),
                            valueType.display(), variable, declared.display())));
        }
    }

    // ------------------------------------------------------------------ logical checks

    /**
     * @param effective condition under which the rule actually fires in the engine:
     *                  {@code cond and not cond(S1) and ... and not cond(Sk)} for every earlier rule Si declared with {@code stop}
     */
    private record Analyzed(RuleNode rule, int order, Dnf own, Expr effective, Dnf reach, List<String> preemptors) {
    }

    private void logic(RuleSetNode rs, List<Diagnostic> out) {
        Map<String, String> typeHints = new HashMap<>();
        rs.schema().types().forEach((k, v) -> typeHints.put(k, v.display()));

        // execution order used by the engine: priority desc, declaration order
        List<RuleNode> ordered = new ArrayList<>(rs.rules());
        ordered.sort(Comparator.comparingInt(RuleNode::priority).reversed()); // stable

        DnfConverter converter = new DnfConverter();
        List<Analyzed> rules = new ArrayList<>();
        List<RuleNode> earlierStops = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            RuleNode rule = ordered.get(i);
            Expr effective = rule.condition();
            List<String> preemptors = new ArrayList<>();
            for (RuleNode stop : earlierStops) {
                effective = new Expr.Binary(Expr.BinaryOp.AND, effective, new Expr.Unary(Expr.UnaryOp.NOT, stop.condition()));
                preemptors.add(stop.name());
            }
            rules.add(new Analyzed(rule, i, converter.convert(rule.condition()), effective,
                    converter.convert(effective), preemptors));
            if (rule.stop()) {
                earlierStops.add(rule);
            }
        }

        Set<String> silent = new HashSet<>();
        for (Analyzed a : rules) {
            if (a.own().isUnsatisfiable()) {
                silent.add(a.rule().name());
                out.add(Diagnostic.of(Severity.WARNING, "DEAD_RULE", a.rule().name(), a.rule().position(),
                        "condition '%s' can never be true, the rule will never fire".formatted(a.rule().conditionExpression())));
            } else if (a.reach().isUnsatisfiable()) {
                silent.add(a.rule().name());
                List<String> blockers = a.preemptors().stream()
                        .filter(p -> overlaps(a.own(), rules.stream().filter(r -> r.rule().name().equals(p)).findFirst().orElseThrow().own()))
                        .toList();
                out.add(Diagnostic.of(Severity.WARNING, "UNREACHABLE_RULE", a.rule().name(), a.rule().position(),
                        "rule can never fire: whenever its condition holds, a higher-precedence rule with 'stop' fires first (%s)"
                                .formatted(String.join(", ", blockers))).withWitness(a.own().satisfiable().get(0).witness(typeHints)));
            }
        }

        for (int i = 0; i < rules.size(); i++) {
            Analyzed first = rules.get(i);
            if (silent.contains(first.rule().name())) continue;
            for (int j = i + 1; j < rules.size(); j++) {
                Analyzed second = rules.get(j);
                if (silent.contains(second.rule().name())) continue;
                duplicate(first, second, out);
                conflict(first, second, typeHints, out);
            }
        }
    }

    private static boolean overlaps(Dnf a, Dnf b) {
        for (Box x : a.satisfiable()) {
            for (Box y : b.satisfiable()) {
                if (!x.intersect(y).isEmpty()) return true;
            }
        }
        return false;
    }

    private void duplicate(Analyzed a, Analyzed b, List<Diagnostic> out) {
        boolean sameCondition = a.rule().condition().equals(b.rule().condition());
        boolean sameActions = a.rule().actions().stream().map(ActionNode::render).toList()
                .equals(b.rule().actions().stream().map(ActionNode::render).toList());
        if (sameCondition && sameActions) {
            out.add(Diagnostic.of(Severity.WARNING, "DUPLICATE_RULE", b.rule().name(), b.rule().position(),
                    "rule is identical to '%s' (same condition and actions)".formatted(a.rule().name())));
        }
    }

    /**
     * Two rules can both fire for one context (their effective regions intersect) and call the same
     * action with different arguments.
     */
    private void conflict(Analyzed a, Analyzed b, Map<String, String> hints, List<Diagnostic> out) {
        if (a.rule().stop()) {
            return; // b's effective region excludes a's condition: they never fire together
        }
        List<String> clashes = new ArrayList<>();
        for (ActionNode x : a.rule().actions()) {
            for (ActionNode y : b.rule().actions()) {
                if (x.target().equals(y.target()) && !x.render().equals(y.render())) {
                    clashes.add(x.render() + " vs " + y.render());
                }
            }
        }
        if (clashes.isEmpty()) {
            return;
        }
        Box overlap = null;
        Map<String, Object> witness = Map.of();
        boolean confirmed = false;
        for (Box x : a.reach().satisfiable()) {
            for (Box y : b.reach().satisfiable()) {
                Box z = x.intersect(y);
                if (z.isEmpty()) continue;
                if (overlap == null) overlap = z;
                Map<String, Object> candidate = z.witness(hints);
                if (holds(a.effective(), candidate) && holds(b.effective(), candidate)) {
                    overlap = z;
                    witness = candidate;
                    confirmed = true;
                    break;
                }
            }
            if (confirmed) break;
        }
        if (overlap == null) {
            return; // effective regions are disjoint: proven that the rules never fire together
        }
        String certainty = confirmed ? "both rules fire for the example context"
                : "possible overlap (conditions contain non-analyzable parts: "
                + overlap.opaqueAtoms().stream().sorted().collect(Collectors.joining(", ")) + ")";
        out.add(new Diagnostic(Severity.WARNING, "CONFLICT",
                "rules '%s' and '%s' can fire together and call the same action or set the same variable with different values (%s); %s; consider priorities with 'stop' or disjoint conditions"
                        .formatted(a.rule().name(), b.rule().name(), String.join("; ", clashes), certainty),
                b.rule().name(), b.rule().position(), witness));
    }

    private static boolean holds(Expr condition, Map<String, Object> context) {
        try {
            return ExpressionEvaluator.test(condition, context);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Convenience: the abstract regions of every rule, for documentation and visualisation. */
    public Map<String, List<String>> regions(RuleSetNode rs) {
        DnfConverter converter = new DnfConverter();
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (RuleNode r : rs.rules()) {
            result.put(r.name(), converter.convert(r.condition()).satisfiable().stream()
                    .map(Objects::toString).toList());
        }
        return result;
    }
}
