package com.calima.search.tools;

import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.io.BufferedWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

/**
 * One benchmark run of the deployed design, with the same workload for every design and scale:
 *
 * <ol>
 *   <li><b>pipeline</b>: submit books 1..BOOKS and measure ingestion (stored documents per second,
 *       completion point: the last INGESTED) and indexing (documents and postings per second,
 *       completion point: the last INDEXED);</li>
 *   <li><b>equivalence</b>: every search backend must give the reference answers for the query set
 *       before any speed is compared;</li>
 *   <li><b>search</b>: closed-loop clients at each level of CONCURRENCY, REPS repetitions of
 *       WARMUP_S + WINDOW_S each, on an idle cluster;</li>
 *   <li><b>mixed</b>: the same search load while EXTRA_BOOKS more books are ingested and indexed;</li>
 *   <li><b>freshness</b>: MARKERS probe books, timed from "update acknowledged" to "correct result
 *       from every ready backend".</li>
 * </ol>
 * CPU, memory, network and data size of every node are sampled throughout. Raw files and the run
 * ID go to results/runs/&lt;run_id&gt;/.
 */
final class Bench {

    private Bench() {
    }

    static void run(Config config) throws Exception {
        Cluster cluster = new Cluster(config);
        String design = cluster.design();
        RunDir run = RunDir.create(config, "bench", design);
        int books = config.getInt("BOOKS", 300);
        int extra = config.getInt("EXTRA_BOOKS", 200);
        List<Integer> concurrency = config.getList("CONCURRENCY", "4,16").stream().map(Integer::parseInt).toList();
        int reps = config.getInt("REPS", 3);
        int warmupS = config.getInt("WARMUP_S", 5);
        int windowS = config.getInt("WINDOW_S", 20);
        int mixedClients = config.getInt("MIXED_CLIENTS", concurrency.get(concurrency.size() - 1));
        int markers = config.getInt("MARKERS", 5);
        long pipelineTimeout = config.getInt("PIPELINE_TIMEOUT_S", 1800) * 1000L;
        List<String> queries = Load.queries(Path.of(config.get("QUERIES", "workload/queries.txt")));

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("books", books);
        parameters.put("extra_books", extra);
        parameters.put("concurrency", concurrency);
        parameters.put("repetitions", reps);
        parameters.put("warmup_s", warmupS);
        parameters.put("window_s", windowS);
        parameters.put("mixed_clients", mixedClients);
        parameters.put("markers", markers);
        parameters.put("queries", queries.size());
        parameters.put("search_timeout_ms", Load.TIMEOUT.toMillis());
        parameters.put("label", config.get("LABEL", ""));
        run.json("parameters.json", parameters);
        Map<String, Object> environment = cluster.environment();
        run.json("environment.json", environment);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("run_id", run.id);
        summary.put("design", design);
        summary.put("label", config.get("LABEL", ""));
        summary.put("physical_hosts_with_workers", environment.get("physical_hosts_with_workers"));
        summary.put("worker_processes", environment.get("worker_processes"));
        summary.put("parameters", parameters);

        try (ResourceSampler sampler = new ResourceSampler(cluster, run);
             BufferedWriter raw = run.csv("search_requests.csv", Load.CSV_HEADER)) {
            if (!config.getBoolean("SKIP_RESET", false)) {
                System.out.println("Resetting the cluster ...");
                cluster.resetAll(false);
            }

            // 1. Ingestion and indexing.
            sampler.phase("pipeline");
            System.out.println("Pipeline: ingesting and indexing books 1.." + books + " ...");
            cluster.submit(IntStream.rangeClosed(1, books).boxed().toList());
            cluster.waitPipeline(pipelineTimeout);
            long indexedAt = System.currentTimeMillis();
            JsonArray tasks = cluster.tasks();
            run.json("tasks.json", tasks);
            Map<String, Object> pipeline = pipelineMetrics(tasks, 1, books);
            summary.put("pipeline", pipeline);
            System.out.println("  " + pipeline);

            // 2. Replicas catch up, then answers must equal the reference.
            sampler.phase("catch-up");
            cluster.waitReplicasCaughtUp(600_000);
            summary.put("replica_catch_up_ms_after_last_index", System.currentTimeMillis() - indexedAt);
            Map<String, Reference.Expected> expected = expected(config, books);
            Map<String, Object> equivalence = Equivalence.check(cluster, expected);
            run.json("equivalence.json", equivalence);
            summary.put("equivalence", Map.of("all_equal", equivalence.get("all_equal"),
                    "matching_per_backend", equivalence.get("matching_per_backend")));
            System.out.println("Equivalence with the reference: " + equivalence.get("matching_per_backend"));

            // 3. Search on an idle cluster.
            List<Map<String, Object>> search = new ArrayList<>();
            for (int clients : concurrency) {
                for (int rep = 1; rep <= reps; rep++) {
                    sampler.phase("search-c" + clients + "-r" + rep);
                    List<Load.Sample> samples = Load.closedLoop(cluster.gateway, queries, clients, warmupS * 1000L, windowS * 1000L, rep);
                    Load.write(raw, "search-c" + clients + "-r" + rep, samples);
                    Map<String, Object> s = new LinkedHashMap<>();
                    s.put("clients", clients);
                    s.put("rep", rep);
                    s.putAll(Load.summarize(samples, windowS));
                    search.add(s);
                    System.out.printf("Search c=%d rep %d: %s qps, mean %s ms, p95 %s ms, errors %s%n", clients, rep, s.get("qps"),
                            s.get("mean_ms"), s.get("p95_ms"), s.get("errors"));
                }
            }
            summary.put("search", search);
            summary.put("search_mean_over_reps", meanOverReps(search));

            // 4. The same search load while more books are ingested and indexed.
            sampler.phase("mixed");
            System.out.println("Mixed: search with " + mixedClients + " clients while indexing " + extra + " more books ...");
            long mixedStart = System.currentTimeMillis();
            cluster.submit(IntStream.rangeClosed(books + 1, books + extra).boxed().toList());
            List<Load.Sample> all = new ArrayList<>();
            AtomicReference<Exception> failure = new AtomicReference<>();
            long[] pipelineDoneAt = {0};
            Thread waiter = new Thread(() -> {
                try {
                    cluster.waitPipeline(pipelineTimeout);
                } catch (Exception e) {
                    failure.set(e);
                }
                pipelineDoneAt[0] = System.currentTimeMillis();
            });
            waiter.start();
            // Short slices, so that the load stops soon after indexing does.
            int round = 0;
            while (waiter.isAlive()) {
                all.addAll(Load.closedLoop(cluster.gateway, queries, mixedClients, 0, 2000, 100 + round++));
            }
            waiter.join();
            // Only requests sent while ingestion and indexing were still running count as "mixed".
            List<Load.Sample> mixed = all.stream().filter(s -> s.sentAtMs() <= pipelineDoneAt[0]).toList();
            Load.write(raw, "mixed", mixed);
            double mixedSeconds = Math.max(0.001, (pipelineDoneAt[0] - mixedStart) / 1000.0);
            Map<String, Object> mixedSearch = Load.summarize(mixed, mixedSeconds);
            Map<String, Object> mixedPipeline = pipelineMetrics(cluster.tasks(), books + 1, books + extra);
            Map<String, Object> mixedSummary = new LinkedHashMap<>();
            mixedSummary.put("clients", mixedClients);
            mixedSummary.put("search_while_indexing", mixedSearch);
            mixedSummary.put("indexing_under_search_load", mixedPipeline);
            mixedSummary.put("duration_s", (System.currentTimeMillis() - mixedStart) / 1000.0);
            Object idle = ((Map<?, ?>) summary.get("search_mean_over_reps")).get(String.valueOf(mixedClients));
            if (idle instanceof Map<?, ?> idleStats && idleStats.get("qps") instanceof Double idleQps && idleQps > 0) {
                mixedSummary.put("search_qps_change_vs_idle_pct", Load.round(((Double) mixedSearch.get("qps") - idleQps) / idleQps * 100));
                mixedSummary.put("search_p95_idle_ms", idleStats.get("p95_ms"));
            }
            summary.put("mixed", mixedSummary);
            System.out.println("  " + mixedSummary);

            // 5. Index freshness.
            sampler.phase("freshness");
            cluster.waitReplicasCaughtUp(600_000);
            List<Map<String, Object>> freshness = freshness(cluster, markers);
            summary.put("freshness", freshness);
            summary.put("freshness_summary", freshnessSummary(freshness));
            System.out.println("Freshness: " + summary.get("freshness_summary"));

            sampler.phase("end");
            Thread.sleep(1500);
            summary.put("resources", sampler.summary());
        }
        run.json("summary.json", summary);
        run.text("summary.md", markdown(summary));
        System.out.println(markdown(summary));
        RunDir.index(config, List.of(run.id, "bench", design, config.get("LABEL", ""), String.valueOf(summary.get("physical_hosts_with_workers")),
                String.valueOf(summary.get("worker_processes")), String.valueOf(System.currentTimeMillis()), run.dir.resolve("summary.json").toString()));
    }

    static Map<String, Reference.Expected> expected(Config config, int books) throws Exception {
        Path cache = Path.of(config.get("RESULTS_DIR", "results/runs")).toAbsolutePath().getParent().resolve("expected")
                .resolve("books-1-" + books + ".json");
        if (Files.exists(cache)) {
            return RunDir.PRETTY.fromJson(Files.readString(cache), new TypeToken<LinkedHashMap<String, Reference.Expected>>() { }.getType());
        }
        Map<String, Reference.Expected> expected = Reference.forBooks(config, IntStream.rangeClosed(1, books).boxed().toList());
        Files.createDirectories(cache.getParent());
        Files.writeString(cache, RunDir.PRETTY.toJson(expected));
        return expected;
    }

    /** Throughput of the books in [from, to]: ingestion and indexing, each with its completion point. */
    static Map<String, Object> pipelineMetrics(JsonArray tasks, int from, int to) {
        long firstQueued = Long.MAX_VALUE;
        long lastIngested = 0;
        long firstIndexClaim = Long.MAX_VALUE;
        long lastIndexed = 0;
        long ingested = 0;
        long indexed = 0;
        long postings = 0;
        long failed = 0;
        Map<String, Integer> ingestBy = new LinkedHashMap<>();
        Map<String, Integer> indexBy = new LinkedHashMap<>();
        for (JsonElement element : tasks) {
            JsonObject t = element.getAsJsonObject();
            int id = t.get("book_id").getAsInt();
            if (id < from || id > to) {
                continue;
            }
            firstQueued = Math.min(firstQueued, t.get("queued_at").getAsLong());
            String state = t.get("state").getAsString();
            if (state.equals("FAILED")) {
                failed++;
            }
            if (!t.get("ingested_at").isJsonNull()) {
                ingested++;
                lastIngested = Math.max(lastIngested, t.get("ingested_at").getAsLong());
                ingestBy.merge(t.get("ingest_worker").getAsString(), 1, Integer::sum);
            }
            if (state.equals("INDEXED")) {
                indexed++;
                postings += t.get("postings").getAsLong();
                lastIndexed = Math.max(lastIndexed, t.get("indexed_at").getAsLong());
                firstIndexClaim = Math.min(firstIndexClaim, t.get("index_claimed_at").getAsLong());
                indexBy.merge(t.get("index_worker").getAsString(), 1, Integer::sum);
            }
        }
        Map<String, Object> m = new LinkedHashMap<>();
        double ingestSeconds = Math.max(0.001, (lastIngested - firstQueued) / 1000.0);
        double indexSeconds = Math.max(0.001, (lastIndexed - firstIndexClaim) / 1000.0);
        m.put("books", to - from + 1);
        m.put("ingested", ingested);
        m.put("indexed", indexed);
        m.put("failed", failed);
        m.put("ingestion_completion_s", Load.round(ingestSeconds));
        m.put("ingestion_docs_per_s", Load.round(ingested / ingestSeconds));
        m.put("indexing_completion_s", Load.round(indexSeconds));
        m.put("indexing_docs_per_s", Load.round(indexed / indexSeconds));
        m.put("indexing_postings_per_s", Math.round(postings / indexSeconds));
        m.put("end_to_end_s", Load.round((lastIndexed - firstQueued) / 1000.0));
        m.put("ingested_by", ingestBy);
        m.put("indexed_by", indexBy);
        return m;
    }

    static Map<String, Object> meanOverReps(List<Map<String, Object>> search) {
        Map<String, List<Map<String, Object>>> byClients = new LinkedHashMap<>();
        for (Map<String, Object> s : search) {
            byClients.computeIfAbsent(String.valueOf(s.get("clients")), k -> new ArrayList<>()).add(s);
        }
        Map<String, Object> means = new LinkedHashMap<>();
        byClients.forEach((clients, list) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            for (String key : List.of("qps", "mean_ms", "p95_ms", "max_ms")) {
                double[] values = list.stream().mapToDouble(s -> ((Number) s.get(key)).doubleValue()).toArray();
                double mean = java.util.Arrays.stream(values).average().orElse(0);
                double sd = Math.sqrt(java.util.Arrays.stream(values).map(v -> (v - mean) * (v - mean)).sum() / Math.max(1, values.length - 1));
                m.put(key, Load.round(mean));
                m.put(key + "_sd", Load.round(sd));
            }
            m.put("errors", list.stream().mapToLong(s -> ((Number) s.get("errors")).longValue()).sum());
            m.put("timeouts", list.stream().mapToLong(s -> ((Number) s.get("timeouts")).longValue()).sum());
            means.put(clients, m);
        });
        return means;
    }

    /** Time from "update acknowledged by the coordinator" to "correct result from each ready backend". */
    static List<Map<String, Object>> freshness(Cluster cluster, int markers) throws Exception {
        Http http = new Http(Duration.ofSeconds(1));
        List<Map<String, Object>> results = new ArrayList<>();
        int salt = (int) (System.currentTimeMillis() / 1000 % 800_000);
        for (int k = 0; k < markers; k++) {
            int id = Corpus.MARKER_BASE + salt + k;
            long submitted = System.currentTimeMillis();
            cluster.submit(List.of(id));
            Matrix.waitIndexed(cluster, id, 120_000);
            long acknowledged = System.currentTimeMillis();
            Map<String, Object> perBackend = new LinkedHashMap<>();
            long worst = 0;
            for (JsonObject backend : cluster.searchPool()) {
                String url = backend.get("url").getAsString() + "/search?q=" + URLEncoder.encode(Corpus.markerTerm(id), StandardCharsets.UTF_8);
                long visible = -1;
                long deadline = acknowledged + 60_000;
                while (System.currentTimeMillis() < deadline) {
                    try {
                        Http.Response response = http.get(url, Duration.ofSeconds(2));
                        if (response.status() == 200 && response.json().get("total").getAsLong() == 1) {
                            visible = System.currentTimeMillis();
                            break;
                        }
                    } catch (Exception e) {
                        // retried until the deadline
                    }
                    Thread.sleep(10);
                }
                long delay = visible < 0 ? -1 : visible - acknowledged;
                perBackend.put(backend.get("worker_id").getAsString(), delay);
                worst = delay < 0 ? Long.MAX_VALUE : Math.max(worst, delay);
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("marker", id);
            r.put("submit_to_acknowledged_ms", acknowledged - submitted);
            r.put("visible_after_ack_ms_per_backend", perBackend);
            r.put("freshness_ms", worst == Long.MAX_VALUE ? -1 : worst);
            results.add(r);
            Thread.sleep(500);
        }
        return results;
    }

    static Map<String, Object> freshnessSummary(List<Map<String, Object>> freshness) {
        double[] values = freshness.stream().mapToDouble(f -> ((Number) f.get("freshness_ms")).doubleValue()).filter(v -> v >= 0).sorted().toArray();
        double[] ack = freshness.stream().mapToDouble(f -> ((Number) f.get("submit_to_acknowledged_ms")).doubleValue()).toArray();
        return Map.of("markers", freshness.size(), "mean_ms", Load.round(java.util.Arrays.stream(values).average().orElse(-1)),
                "max_ms", values.length == 0 ? -1 : values[values.length - 1],
                "mean_submit_to_ack_ms", Load.round(java.util.Arrays.stream(ack).average().orElse(-1)));
    }

    @SuppressWarnings("unchecked")
    static String markdown(Map<String, Object> s) {
        StringBuilder md = new StringBuilder();
        md.append("# Benchmark ").append(s.get("run_id")).append("\n\n");
        md.append("Design **").append(s.get("design")).append("**, configuration `").append(s.get("label")).append("`: ")
                .append(s.get("physical_hosts_with_workers")).append(" physical host(s) with workers, ")
                .append(s.get("worker_processes")).append(" worker process(es).\n\n");
        Map<String, Object> p = (Map<String, Object>) s.get("pipeline");
        md.append("## Pipeline\n\n| Measure | Value |\n|---|---|\n");
        for (String key : List.of("books", "ingested", "indexed", "failed", "ingestion_docs_per_s", "ingestion_completion_s",
                "indexing_docs_per_s", "indexing_postings_per_s", "indexing_completion_s", "end_to_end_s")) {
            md.append("| ").append(key).append(" | ").append(p.get(key)).append(" |\n");
        }
        md.append("\nReplica catch-up after the last update: ").append(s.get("replica_catch_up_ms_after_last_index")).append(" ms. ");
        md.append("Equivalence with the reference: ").append(s.get("equivalence")).append(".\n\n");
        md.append("## Search on an idle cluster (mean of repetitions, ± sd)\n\n| Clients | qps | mean ms | p95 ms | max ms | errors | timeouts |\n|---|---|---|---|---|---|---|\n");
        ((Map<String, Object>) s.get("search_mean_over_reps")).forEach((clients, v) -> {
            Map<String, Object> m = (Map<String, Object>) v;
            md.append(String.format(Locale.ROOT, "| %s | %s ± %s | %s ± %s | %s ± %s | %s | %s | %s |%n", clients, m.get("qps"), m.get("qps_sd"),
                    m.get("mean_ms"), m.get("mean_ms_sd"), m.get("p95_ms"), m.get("p95_ms_sd"), m.get("max_ms"), m.get("errors"), m.get("timeouts")));
        });
        md.append("\n## Search while indexing\n\n").append(s.get("mixed")).append("\n\n");
        md.append("## Index freshness\n\n").append(s.get("freshness_summary")).append("\n\n");
        md.append("## Resources per phase and node\n\n| Phase | Node | mean process CPU | mean host CPU | max heap MB | net rx MB/s | net tx MB/s | docs MB | index MB |\n|---|---|---|---|---|---|---|---|---|\n");
        for (Map<String, Object> r : (List<Map<String, Object>>) s.get("resources")) {
            md.append("| ").append(r.get("phase")).append(" | ").append(r.get("node")).append(" | ").append(r.get("mean_process_cpu"))
                    .append(" | ").append(r.get("mean_host_cpu")).append(" | ").append(r.get("max_heap_mb")).append(" | ")
                    .append(r.get("net_rx_mb_per_s")).append(" | ").append(r.get("net_tx_mb_per_s")).append(" | ")
                    .append(r.get("docs_mb")).append(" | ").append(r.get("index_mb")).append(" |\n");
        }
        return md.toString();
    }
}
