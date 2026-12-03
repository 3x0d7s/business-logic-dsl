package dev.kyut.dsl.loader;

import dev.kyut.dsl.analysis.AnalysisReport;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.testing.TestCaseResult;

import java.util.List;

/** Everything the loader learned about a rule file: AST, executable rules, analysis findings and test results. */
public record LoadResult(String source, RuleSetNode ast, RuleSet ruleSet, AnalysisReport report, List<TestCaseResult> tests) {
    public LoadResult {
        tests = List.copyOf(tests);
    }

    public boolean testsPassed() {
        return tests.stream().allMatch(TestCaseResult::passed);
    }
}
