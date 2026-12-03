package dev.kyut.dsl.cli;

import dev.kyut.dsl.analysis.AnalysisReport;
import dev.kyut.dsl.analysis.RuleSetAnalyzer;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.DslSyntaxException;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.testing.RuleSetTestRunner;
import dev.kyut.dsl.testing.TestCaseResult;

import java.nio.file.Path;
import java.util.List;

/**
 * Command-line checker for rule files, usable locally and in CI:
 * <pre>
 *   java -cp business-logic-dsl.jar:... dev.kyut.dsl.cli.DslLint rules/*.dsl
 * </pre>
 * Prints syntax errors, analyzer findings and embedded test results. Exit code: 0 = ok, 1 = errors
 * or failed tests, 2 = warnings only (with {@code --strict}).
 */
public final class DslLint {
    private DslLint() {
    }

    public static void main(String[] args) {
        boolean strict = List.of(args).contains("--strict");
        int exit = 0;
        for (String arg : args) {
            if (arg.startsWith("--")) continue;
            exit = Math.max(exit, lint(Path.of(arg), strict));
        }
        System.exit(exit);
    }

    public static int lint(Path file, boolean strict) {
        System.out.println("== " + file);
        String source = DefaultRuleSetLoader.readFile(file);
        RuleSetNode ast;
        try {
            ast = new AntlrRuleSetParser().parse(source);
        } catch (DslSyntaxException e) {
            System.out.println(e.getMessage());
            return 1;
        }
        AnalysisReport report = new RuleSetAnalyzer().analyze(ast);
        System.out.println(report.format());
        if (report.hasErrors()) {
            return 1;
        }
        // actions are never invoked in tests, so any bean resolver will do
        var ruleSet = new RuleSetCompiler(beanName -> new Object()).compile(ast);
        List<TestCaseResult> tests = new RuleSetTestRunner().run(ruleSet, ast.tests());
        tests.forEach(t -> System.out.println(t.format()));
        if (!tests.isEmpty()) {
            long passed = tests.stream().filter(TestCaseResult::passed).count();
            System.out.println(passed + "/" + tests.size() + " embedded test(s) passed");
        }
        if (tests.stream().anyMatch(t -> !t.passed())) {
            return 1;
        }
        return strict && !report.warnings().isEmpty() ? 2 : 0;
    }
}
