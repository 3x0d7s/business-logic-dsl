package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;

import java.nio.file.Path;

public interface RuleSetLoader {
    RuleSet load(String source);

    RuleSet loadFromClasspath(String classpathLocation);

    RuleSet loadFromFile(Path path);

    /** Full pipeline result (analysis report, embedded test results). */
    default LoadResult loadWithReport(String source) {
        throw new UnsupportedOperationException("loadWithReport is not supported by " + getClass().getName());
    }

    default String readClasspath(String classpathLocation) {
        throw new UnsupportedOperationException();
    }
}
