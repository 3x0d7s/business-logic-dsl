package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;

import java.nio.file.Path;

public interface RuleSetLoader {
    RuleSet load(String source);

    RuleSet loadFromClasspath(String classpathLocation);

    RuleSet loadFromFile(Path path);
}
