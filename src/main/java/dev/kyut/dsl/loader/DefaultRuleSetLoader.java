package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.parser.RuleSetParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class DefaultRuleSetLoader implements RuleSetLoader {
    private final RuleSetParser parser;
    private final RuleSetCompiler compiler;
    private final RuleSetValidator validator;
    private final ClassLoader classLoader;

    public DefaultRuleSetLoader(RuleSetParser parser, RuleSetCompiler compiler) {
        this(parser, compiler, new DefaultRuleSetValidator(), Thread.currentThread().getContextClassLoader());
    }

    public DefaultRuleSetLoader(
            RuleSetParser parser,
            RuleSetCompiler compiler,
            RuleSetValidator validator,
            ClassLoader classLoader
    ) {
        this.parser = Objects.requireNonNull(parser, "parser cannot be null");
        this.compiler = Objects.requireNonNull(compiler, "compiler cannot be null");
        this.validator = Objects.requireNonNull(validator, "validator cannot be null");
        this.classLoader = Objects.requireNonNull(classLoader, "classLoader cannot be null");
    }

    @Override
    public RuleSet load(String source) {
        RuleSet ruleSet = compiler.compile(parser.parse(source));
        validator.validate(ruleSet);
        return ruleSet;
    }

    @Override
    public RuleSet loadFromClasspath(String classpathLocation) {
        String normalized = normalizeClasspathLocation(classpathLocation);
        try (InputStream inputStream = classLoader.getResourceAsStream(normalized)) {
            if (inputStream == null) {
                throw new IllegalArgumentException("Classpath DSL source was not found: " + classpathLocation);
            }
            return load(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read classpath DSL source: " + classpathLocation, e);
        }
    }

    @Override
    public RuleSet loadFromFile(Path path) {
        try {
            String source = Files.readString(path);
            return load(source);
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
