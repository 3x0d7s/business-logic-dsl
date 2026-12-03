package dev.kyut.dsl.loader;

import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.registry.RuleRegistry;
import dev.kyut.dsl.registry.RuleSetVersion;
import dev.kyut.dsl.registry.VersionedRuleRegistry;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Transactional activation of rule sets: a new rule set replaces the active one only after it was parsed,
 * analyzed and tested successfully; otherwise the exception is thrown and the active rules stay unchanged.
 */
public class RuleSetManager {
    private final RuleSetLoader loader;
    private final RuleRegistry registry;

    public RuleSetManager(RuleSetLoader loader, RuleRegistry registry) {
        this.loader = Objects.requireNonNull(loader, "loader cannot be null");
        this.registry = Objects.requireNonNull(registry, "registry cannot be null");
    }

    public RuleSet loadAndReplace(String source) {
        return activate(source, "inline");
    }

    /** @param origin where the source came from (file path, URL, ...), stored in the version history */
    public RuleSet loadAndReplace(String source, String origin) {
        return activate(source, origin);
    }

    public RuleSet loadAndReplaceFromClasspath(String classpathLocation) {
        return activate(loader.readClasspath(classpathLocation), classpathLocation);
    }

    public RuleSet loadAndReplaceFromFile(Path path) {
        return activate(DefaultRuleSetLoader.readFile(path), path.toString());
    }

    /** Validate a candidate rule file without activating it (analysis + embedded tests). */
    public LoadResult check(String source) {
        return loader.loadWithReport(source);
    }

    /** Re-activate the previous rule set; requires a {@link VersionedRuleRegistry}. */
    public Optional<RuleSetVersion> rollback() {
        if (registry instanceof VersionedRuleRegistry versioned) {
            return versioned.rollback();
        }
        throw new UnsupportedOperationException("Rollback requires VersionedRuleRegistry");
    }

    private RuleSet activate(String source, String origin) {
        RuleSet ruleSet;
        try {
            ruleSet = loader.loadWithReport(source).ruleSet();
        } catch (UnsupportedOperationException e) {
            ruleSet = loader.load(source);
        }
        registry.replace(ruleSet, source, origin);
        return ruleSet;
    }
}
