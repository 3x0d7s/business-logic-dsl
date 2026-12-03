package dev.kyut.dsl.analysis.logic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Conjunction of atomic conditions in abstract form: a constraint per variable ("box" in the space of
 * context values) plus atoms the analyzer cannot interpret (opaque atoms, kept symbolically with polarity).
 */
public final class Box {
    public static final Box TOP = new Box(Map.of(), Set.of(), Set.of());

    private final Map<String, VarConstraint> vars;
    private final Set<String> positiveOpaque;
    private final Set<String> negativeOpaque;

    public Box(Map<String, VarConstraint> vars, Set<String> positiveOpaque, Set<String> negativeOpaque) {
        this.vars = Map.copyOf(vars);
        this.positiveOpaque = Set.copyOf(positiveOpaque);
        this.negativeOpaque = Set.copyOf(negativeOpaque);
    }

    public static Box of(String var, VarConstraint c) {
        return new Box(Map.of(var, c), Set.of(), Set.of());
    }

    public static Box opaque(String atom, boolean positive) {
        return positive ? new Box(Map.of(), Set.of(atom), Set.of()) : new Box(Map.of(), Set.of(), Set.of(atom));
    }

    public static Box bottom() {
        return of("$false", VarConstraint.isNull().intersect(VarConstraint.notNull()));
    }

    public Box intersect(Box other) {
        Map<String, VarConstraint> merged = new HashMap<>(vars);
        other.vars.forEach((k, v) -> merged.merge(k, v, VarConstraint::intersect));
        Set<String> pos = new HashSet<>(positiveOpaque);
        pos.addAll(other.positiveOpaque);
        Set<String> neg = new HashSet<>(negativeOpaque);
        neg.addAll(other.negativeOpaque);
        return new Box(merged, pos, neg);
    }

    public boolean isEmpty() {
        if (vars.values().stream().anyMatch(VarConstraint::isEmpty)) {
            return true;
        }
        for (String atom : positiveOpaque) {
            if (negativeOpaque.contains(atom)) return true; // X and not X
        }
        return false;
    }

    /** Sound check of {@code this ⊇ other}. */
    public boolean contains(Box other) {
        if (other.isEmpty()) return true;
        for (Map.Entry<String, VarConstraint> e : vars.entrySet()) {
            VarConstraint mine = e.getValue();
            VarConstraint theirs = other.vars.getOrDefault(e.getKey(), VarConstraint.TOP);
            if (!mine.contains(theirs)) return false;
        }
        return other.positiveOpaque.containsAll(positiveOpaque) && other.negativeOpaque.containsAll(negativeOpaque);
    }

    public boolean hasOpaqueAtoms() {
        return !positiveOpaque.isEmpty() || !negativeOpaque.isEmpty();
    }

    public Set<String> opaqueAtoms() {
        Set<String> all = new HashSet<>(positiveOpaque);
        all.addAll(negativeOpaque);
        return all;
    }

    public Map<String, VarConstraint> vars() {
        return vars;
    }

    /**
     * Builds a concrete context satisfying the box constraints. Variable paths such as
     * {@code customer.tier} become nested maps.
     */
    public Map<String, Object> witness(Map<String, String> typeHints) {
        Map<String, Object> ctx = new LinkedHashMap<>();
        vars.keySet().stream().sorted().forEach(path -> {
            if (path.startsWith("$")) return;
            Object value = vars.get(path).sample(typeHints.get(path));
            put(ctx, path, value);
        });
        return ctx;
    }

    @SuppressWarnings("unchecked")
    private static void put(Map<String, Object> ctx, String path, Object value) {
        String[] parts = path.split("\\.");
        Map<String, Object> current = ctx;
        for (int i = 0; i < parts.length - 1; i++) {
            Object next = current.get(parts[i]);
            if (!(next instanceof Map)) {
                next = new LinkedHashMap<String, Object>();
                current.put(parts[i], next);
            }
            current = (Map<String, Object>) next;
        }
        current.put(parts[parts.length - 1], value);
    }

    @Override
    public String toString() {
        return vars + (hasOpaqueAtoms() ? " +" + positiveOpaque + " -" + negativeOpaque : "");
    }
}
