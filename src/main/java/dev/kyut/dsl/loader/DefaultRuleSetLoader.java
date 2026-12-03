package dev.kyut.dsl.loader;

import dev.kyut.dsl.analysis.AnalysisReport;
import dev.kyut.dsl.analysis.Diagnostic;
import dev.kyut.dsl.analysis.RuleSetAnalyzer;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.parser.RuleSetParser;
import dev.kyut.dsl.testing.RuleSetTestRunner;
import dev.kyut.dsl.testing.TestCaseResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Loading pipeline: parse → static analysis → compile → validate → embedded tests.
 * A rule set is returned only if there are no errors (and, if configured, no warnings) and all embedded
 * tests pass; otherwise a {@link RuleSetValidationException} with all diagnostics is thrown.
 */
public class DefaultRuleSetLoader implements RuleSetLoader {
    private static final Logger log = LoggerFactory.getLogger(DefaultRuleSetLoader.class);

    private final RuleSetParser parser;
    private final RuleSetCompiler compiler;
    private final RuleSetValidator validator;
    private final ClassLoader classLoader;
    private final RuleSetAnalyzer analyzer;
    private final RuleSetTestRunner testRunner = new RuleSetTestRunner();
    private final LoaderPolicy policy;

    /**
     * @param failOnWarnings reject rule sets with analyzer warnings (dead/unreachable/conflicting rules)
     * @param runEmbeddedTests execute {@code test} blocks and reject the rule set if any fails
     */
    public record LoaderPolicy(boolean failOnWarnings, boolean runEmbeddedTests) {
        public static LoaderPolicy defaults() {
            return new LoaderPolicy(false, true);
        }
    }

    public DefaultRuleSetLoader(RuleSetParser parser, RuleSetCompiler compiler) {
        this(parser, compiler, new DefaultRuleSetValidator(), Thread.currentThread().getContextClassLoader());
    }

    public DefaultRuleSetLoader(RuleSetParser parser, RuleSetCompiler compiler, RuleSetValidator validator,
                                ClassLoader classLoader) {
        this(parser, compiler, validator, classLoader,
                new RuleSetAnalyzer(compiler == null ? null : compiler.beanResolver()), LoaderPolicy.defaults());
    }

    public DefaultRuleSetLoader(RuleSetParser parser, RuleSetCompiler compiler, RuleSetValidator validator,
                                ClassLoader classLoader, RuleSetAnalyzer analyzer, LoaderPolicy policy) {
        this.parser = Objects.requireNonNull(parser, "parser cannot be null");
        this.compiler = Objects.requireNonNull(compiler, "compiler cannot be null");
        this.validator = Objects.requireNonNull(validator, "validator cannot be null");
        this.classLoader = Objects.requireNonNull(classLoader, "classLoader cannot be null");
        this.analyzer = Objects.requireNonNull(analyzer, "analyzer cannot be null");
        this.policy = Objects.requireNonNull(policy, "policy cannot be null");
    }

    @Override
    public RuleSet load(String source) {
        return loadWithReport(source).ruleSet();
    }

    @Override
    public LoadResult loadWithReport(String source) {
        RuleSetNode ast = parser.parse(source);
        AnalysisReport report = analyzer.analyze(ast);
        report.warnings().forEach(w -> log.warn("DSL {}", w.format()));
        if (report.hasErrors() || (policy.failOnWarnings() && !report.warnings().isEmpty())) {
            throw new RuleSetValidationException("Rule set rejected by static analysis:\n" + report.format(),
                    report.diagnostics());
        }
        RuleSet ruleSet = compiler.compile(ast);
        validator.validate(ruleSet);

        List<TestCaseResult> tests = policy.runEmbeddedTests()
                ? testRunner.run(ruleSet, ast.tests())
                : List.of();
        List<TestCaseResult> failed = tests.stream().filter(t -> !t.passed()).toList();
        if (!failed.isEmpty()) {
            List<Diagnostic> diagnostics = new ArrayList<>(report.diagnostics());
            for (TestCaseResult t : failed) {
                diagnostics.add(Diagnostic.of(dev.kyut.dsl.analysis.Severity.ERROR, "TEST_FAILED", null,
                        null, t.format()));
            }
            throw new RuleSetValidationException("Embedded test(s) failed:\n"
                    + failed.stream().map(TestCaseResult::format).collect(Collectors.joining("\n")), diagnostics);
        }
        return new LoadResult(source, ast, ruleSet, report, tests);
    }

    @Override
    public RuleSet loadFromClasspath(String classpathLocation) {
        return load(readClasspath(classpathLocation));
    }

    @Override
    public String readClasspath(String classpathLocation) {
        String normalized = normalizeClasspathLocation(classpathLocation);
        try (InputStream inputStream = classLoader.getResourceAsStream(normalized)) {
            if (inputStream == null) {
                throw new IllegalArgumentException("Classpath DSL source was not found: " + classpathLocation);
            }
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read classpath DSL source: " + classpathLocation, e);
        }
    }

    @Override
    public RuleSet loadFromFile(Path path) {
        return load(readFile(path));
    }

    public static String readFile(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read DSL file: " + path, e);
        }
    }

    private String normalizeClasspathLocation(String classpathLocation) {
        String location = Objects.requireNonNull(classpathLocation, "classpathLocation cannot be null");
        if (location.startsWith("classpath:")) {
            return location.substring("classpath:".length());
        }
        if (location.startsWith("/")) {
            return location.substring(1);
        }
        return location;
    }
}
