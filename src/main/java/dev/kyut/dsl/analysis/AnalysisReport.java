package dev.kyut.dsl.analysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public record AnalysisReport(List<Diagnostic> diagnostics) {
    public AnalysisReport {
        List<Diagnostic> sorted = new ArrayList<>(diagnostics);
        sorted.sort(Comparator.comparing(Diagnostic::severity)
                .thenComparingInt(d -> d.position().line())
                .thenComparingInt(d -> d.position().column()));
        diagnostics = List.copyOf(sorted);
    }

    public static AnalysisReport empty() {
        return new AnalysisReport(List.of());
    }

    public List<Diagnostic> errors() {
        return bySeverity(Severity.ERROR);
    }

    public List<Diagnostic> warnings() {
        return bySeverity(Severity.WARNING);
    }

    public List<Diagnostic> bySeverity(Severity s) {
        return diagnostics.stream().filter(d -> d.severity() == s).toList();
    }

    public List<Diagnostic> byCode(String code) {
        return diagnostics.stream().filter(d -> d.code().equals(code)).toList();
    }

    public boolean hasErrors() {
        return !errors().isEmpty();
    }

    public AnalysisReport merge(AnalysisReport other) {
        List<Diagnostic> all = new ArrayList<>(diagnostics);
        all.addAll(other.diagnostics);
        return new AnalysisReport(all);
    }

    public String format() {
        if (diagnostics.isEmpty()) {
            return "No problems found.";
        }
        return diagnostics.stream().map(Diagnostic::format).collect(Collectors.joining("\n"))
                + "\n" + errors().size() + " error(s), " + warnings().size() + " warning(s), "
                + bySeverity(Severity.INFO).size() + " info";
    }
}
