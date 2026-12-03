package dev.kyut.dsl.bench;

import dev.kyut.dsl.analysis.RuleSetAnalyzer;
import dev.kyut.dsl.ast.RuleSetNode;
import dev.kyut.dsl.condition.SpelCondition;
import dev.kyut.dsl.core.Rule;
import dev.kyut.dsl.core.RuleContext;
import dev.kyut.dsl.core.RuleSet;
import dev.kyut.dsl.engine.RuleEngine;
import dev.kyut.dsl.loader.DefaultRuleSetLoader;
import dev.kyut.dsl.parser.AntlrRuleSetParser;
import dev.kyut.dsl.parser.RuleSetCompiler;
import dev.kyut.dsl.registry.InMemoryRuleRegistry;

import java.util.List;
import java.util.Locale;

/**
 * Micro-benchmark for chapter 4 ("efficiency evaluation"). Not a JMH benchmark: numbers are indicative,
 * measured after warm-up, median of 5 runs.
 * Run: {@code mvn -q test-compile exec:java -Dexec.mainClass=dev.kyut.dsl.bench.EngineBenchmark -Dexec.classpathScope=test}
 */
public final class EngineBenchmark {
    public static class Sink {
        public long hits;

        public void hit(long id) {
            hits += id;
        }
    }

    private static volatile long blackhole;

    public static void main(String[] args) {
        System.out.printf(Locale.ROOT, "Java %s, %s, %d CPU%n", System.getProperty("java.version"),
                System.getProperty("os.name"), Runtime.getRuntime().availableProcessors());
        System.out.println("rules | parse+analyze+compile, ms | analyze only, ms | engine (DSL v2), us/event | engine (v1 SpEL), us/event | hand-written Java, us/event");
        for (int n : new int[]{10, 50, 100, 500, 1000}) {
            row(n);
        }
    }

    static String source(int n) {
        StringBuilder sb = new StringBuilder("context { amount: number, tier: string, vip: boolean }\n");
        for (int i = 0; i < n; i++) {
            sb.append("rule R").append(i).append(" when #amount > ").append(i * 10)
                    .append(" and #tier == \"T").append(i % 5).append("\" and not #vip then sink.hit(").append(i).append(")\n");
        }
        return sb.toString();
    }

    static void row(int n) {
        Sink sink = new Sink();
        String src = source(n);
        DefaultRuleSetLoader loader = new DefaultRuleSetLoader(new AntlrRuleSetParser(), new RuleSetCompiler(b -> sink));

        double loadMs = median(() -> blackhole += loader.load(src).rules().size(), 3, 5) / 1e6;
        RuleSetNode ast = new AntlrRuleSetParser().parse(src);
        double analyzeMs = median(() -> blackhole += new RuleSetAnalyzer().analyze(ast).diagnostics().size(), 3, 5) / 1e6;

        RuleSet v2 = loader.load(src);
        RuleSet v1 = new RuleSet(v2.rules().stream().map(r -> new Rule(r.name(),
                new SpelCondition(r.condition().toString().replace(" and ", " and ").replace("not #vip", "!#vip")),
                r.actions())).toList());
        RuleContext ctx = new RuleContext().put("amount", 2500).put("tier", "T3").put("vip", false);

        var r2 = engine(v2).execute(ctx);
        var r1 = engine(v1).execute(ctx);
        if (r1.matchedRules() != r2.matchedRules() || !r1.failures().isEmpty() || !r2.failures().isEmpty()) {
            throw new IllegalStateException("engines disagree: " + r1.matchedRules() + " vs " + r2.matchedRules()
                    + " " + r1.failures());
        }
        int events = Math.max(200, 200_000 / n);
        double dsl = perEvent(engine(v2), ctx, events);
        double spel = perEvent(engine(v1), ctx, events);
        double java = median(() -> {
            for (int e = 0; e < events; e++) {
                int amount = (Integer) ctx.get("amount");
                String tier = (String) ctx.get("tier");
                boolean vip = (Boolean) ctx.get("vip");
                for (int i = 0; i < n; i++) {
                    if (amount > i * 10 && tier.equals("T" + (i % 5)) && !vip) sink.hit(i);
                }
            }
        }, 3, 5) / 1e3 / events;
        System.out.printf(Locale.ROOT, "%5d | %26.1f | %16.1f | %25.2f | %25.2f | %26.3f%n", n, loadMs, analyzeMs, dsl, spel, java);
    }

    private static RuleEngine engine(RuleSet rs) {
        InMemoryRuleRegistry registry = new InMemoryRuleRegistry();
        registry.replace(rs);
        return new RuleEngine(registry);
    }

    private static double perEvent(RuleEngine engine, RuleContext ctx, int events) {
        return median(() -> {
            for (int e = 0; e < events; e++) blackhole += engine.execute(ctx).matchedRules();
        }, 3, 5) / 1e3 / events;
    }

    private static double median(Runnable task, int warmup, int runs) {
        for (int i = 0; i < warmup; i++) task.run();
        long[] t = new long[runs];
        for (int i = 0; i < runs; i++) {
            long s = System.nanoTime();
            task.run();
            t[i] = System.nanoTime() - s;
        }
        java.util.Arrays.sort(t);
        return t[runs / 2];
    }

    @SuppressWarnings("unused")
    private static List<Object> keep() {
        return List.of(blackhole);
    }
}
