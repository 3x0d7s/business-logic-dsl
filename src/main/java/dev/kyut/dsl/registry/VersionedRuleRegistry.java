package dev.kyut.dsl.registry;

import dev.kyut.dsl.core.RuleSet;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Thread-safe registry that keeps a bounded history of activated rule sets and supports rollback.
 * Activation is atomic: readers ({@code RuleEngine}) always see one complete rule set.
 */
public class VersionedRuleRegistry implements RuleRegistry {
    private final int maxHistory;
    private final Clock clock;
    private final Deque<RuleSetVersion> history = new ArrayDeque<>();
    private volatile RuleSetVersion current;
    private int nextVersion = 1;

    public VersionedRuleRegistry() {
        this(20, Clock.systemUTC());
    }

    public VersionedRuleRegistry(int maxHistory, Clock clock) {
        if (maxHistory < 1) throw new IllegalArgumentException("maxHistory must be >= 1");
        this.maxHistory = maxHistory;
        this.clock = Objects.requireNonNull(clock);
        this.current = new RuleSetVersion(0, clock.instant(), "empty", null, RuleSet.empty());
    }

    @Override
    public RuleSet getRuleSet() {
        return current.ruleSet();
    }

    @Override
    public void replace(RuleSet ruleSet) {
        replace(ruleSet, null, "api");
    }

    @Override
    public synchronized void replace(RuleSet ruleSet, String source, String origin) {
        Objects.requireNonNull(ruleSet, "ruleSet cannot be null");
        RuleSetVersion version = new RuleSetVersion(nextVersion++, clock.instant(), origin,
                source == null ? null : sha256(source), ruleSet);
        if (current.version() > 0) {
            history.push(current);
            while (history.size() > maxHistory) {
                history.removeLast();
            }
        }
        current = version;
    }

    public RuleSetVersion currentVersion() {
        return current;
    }

    /** Newest first, excluding the current version. */
    public synchronized List<RuleSetVersion> history() {
        return List.copyOf(history);
    }

    /** Re-activates the previous version. Empty if there is none. */
    public synchronized Optional<RuleSetVersion> rollback() {
        if (history.isEmpty()) {
            return Optional.empty();
        }
        current = history.pop();
        return Optional.of(current);
    }

    public synchronized Optional<RuleSetVersion> rollbackTo(int version) {
        if (history.stream().noneMatch(v -> v.version() == version)) {
            return Optional.empty();
        }
        RuleSetVersion candidate;
        do {
            candidate = history.pop();
        } while (candidate.version() != version);
        current = candidate;
        return Optional.of(candidate);
    }

    private static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
