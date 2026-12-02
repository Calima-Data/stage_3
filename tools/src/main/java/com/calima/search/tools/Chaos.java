package com.calima.search.tools;

import com.calima.search.common.Config;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * A fault experiment under load. From a healthy baseline (BASE_BOOKS indexed and every replica
 * caught up), the runner sends searches at a fixed RATE and submits INGEST_BOOKS more books, so
 * that queries, ingestion and indexing are all active. After BEFORE_S seconds it takes the victim
 * nodes down together:
 * <ul>
 *   <li>{@code FAULT=halt}: a controlled process stop of each victim's worker, which its supervisor
 *       restarts after DOWN_S seconds;</li>
 *   <li>{@code FAULT=manual}: an operator disconnects the machines (network cable) when told and
 *       presses Enter, then reconnects them after DOWN_S seconds and presses Enter again.</li>
 * </ul>
 * It keeps the load running until the victims serve again and AFTER_S seconds more, waits for every
 * task to finish, and checks data integrity. Availability (failed requests, periods with no
 * successful answer, latency) and integrity (lost, duplicated or stale data) are reported separately.
 */
final class Chaos {

    private Chaos() {
    }

    static void run(Config config) throws Exception {
        Cluster cluster = new Cluster(config);
        String design = cluster.design();
        String scenario = config.get("SCENARIO", "one-node");
        int victimsCount = switch (scenario) {
            case "one-node" -> 1;
            case "two-nodes" -> 2;
            case "three-nodes" -> 3;
            default -> throw new IllegalArgumentException("SCENARIO must be one-node, two-nodes or three-nodes");
        };
        String fault = config.get("FAULT", "halt");
        int downS = config.getInt("DOWN_S", 40);
        int beforeS = config.getInt("BEFORE_S", 20);
        int afterS = config.getInt("AFTER_S", 30);
        int rate = config.getInt("RATE", 40);
        int baseBooks = config.getInt("BASE_BOOKS", 150);
        int ingestBooks = config.getInt("INGEST_BOOKS", 300);
        int tolerance = config.getInt("DECLARED_TOLERANCE", design.equals("B") ? config.getInt("HZ_BACKUPS", 1) : 1);
        RunDir run = RunDir.create(config, "chaos-" + scenario, design);
        List<String> queries = Load.queries(Path.of(config.get("QUERIES", "workload/queries.txt")));

        // A healthy, comparable baseline.
        System.out.println("Baseline: reset and index " + baseBooks + " books ...");
        cluster.resetAll(false);
        cluster.submit(IntStream.rangeClosed(1, baseBooks).boxed().toList());
        cluster.waitPipeline(1_800_000);
        cluster.waitReplicasCaughtUp(600_000);
        List<JsonObject> workers = new ArrayList<>(cluster.aliveWorkers());
        workers.sort(Comparator.comparing(w -> w.get("worker_id").getAsString()));
        List<String> victimIds = config.getList("VICTIMS", "");
        if (victimIds.isEmpty()) {
            // By default the last workers in name order, so the first one stays up across scenarios.
            victimIds = workers.subList(Math.max(0, workers.size() - victimsCount), workers.size()).stream()
                    .map(w -> w.get("worker_id").getAsString()).toList();
        }
        if (victimIds.size() >= workers.size()) {
            throw new IllegalStateException("Cannot stop " + victimIds.size() + " of " + workers.size() + " workers: none would survive");
        }
        Map<String, String> urls = new HashMap<>();
        workers.forEach(w -> urls.put(w.get("worker_id").getAsString(), w.get("url").getAsString()));
        run.json("environment.json", cluster.environment());

        long eventsStart = cluster.lastEventId();
        long t0 = System.currentTimeMillis();
        Map<String, Object> timeline = new LinkedHashMap<>();
        timeline.put("load_start", t0);
        long faultAt;
        long leftAt;
        long recoveredAt;
        try (ResourceSampler sampler = new ResourceSampler(cluster, run);
             Load.OpenLoop load = new Load.OpenLoop(cluster.gateway, queries, rate, 11)) {
            sampler.phase("before");
            // The new books arrive two seconds before the fault, so ingestion and indexing are
            // certainly running when the nodes go down.
            Thread.sleep(Math.max(0, beforeS - 2) * 1000L);
            cluster.submit(IntStream.rangeClosed(baseBooks + 1, baseBooks + ingestBooks).boxed().toList());
            timeline.put("books_submitted", System.currentTimeMillis());
            Thread.sleep(Math.min(2, beforeS) * 1000L);

            BufferedReader console = new BufferedReader(new InputStreamReader(System.in));
            if (fault.equals("manual")) {
                System.out.println("\n>>> Disconnect now the machine(s) of " + victimIds + " (unplug the network cable), then press Enter.");
                console.readLine();
                faultAt = System.currentTimeMillis();
            } else {
                faultAt = System.currentTimeMillis();
                for (String victim : victimIds) {
                    cluster.halt(urls.get(victim), downS * 1000L);
                }
            }
            timeline.put("fault", faultAt);
            sampler.phase("fault");
            System.out.println("Fault injected (" + fault + ") on " + victimIds + "; waiting for recovery ...");
            if (fault.equals("manual")) {
                Thread.sleep(downS * 1000L);
                System.out.println("\n>>> Reconnect the machine(s) of " + victimIds + " now, then press Enter.");
                console.readLine();
                timeline.put("reconnected", System.currentTimeMillis());
            }
            List<String> finalVictims = victimIds;
            // First the registry must notice the loss; only then can a return to the pool be a recovery.
            Cluster.waitFor("victims out of the search pool", 120_000,
                    () -> finalVictims.stream().noneMatch(v -> Trace.inPool(cluster, v)));
            leftAt = System.currentTimeMillis();
            timeline.put("victims_out_of_pool", leftAt);
            Cluster.waitFor("victims back in the search pool", downS * 1000L + 300_000,
                    () -> finalVictims.stream().allMatch(v -> Trace.inPool(cluster, v)));
            recoveredAt = System.currentTimeMillis();
            timeline.put("victims_ready_again", recoveredAt);
            sampler.phase("after");
            Thread.sleep(afterS * 1000L);
            cluster.waitPipeline(900_000);
            timeline.put("pipeline_done", System.currentTimeMillis());
            sampler.phase("end");
            load.close();
            Thread.sleep(1500);
            run.json("resources_summary.json", sampler.summary());

            List<Load.Sample> samples = new ArrayList<>(load.samples);
            samples.sort(Comparator.comparingLong(Load.Sample::sentAtMs));
            try (BufferedWriter writer = run.csv("requests.csv", Load.CSV_HEADER)) {
                Load.write(writer, scenario, samples);
            }
            JsonArray events = cluster.events(eventsStart);
            run.json("events.json", events);
            run.json("gateway_pool_events.json", cluster.get(cluster.gatewayAdmin + "/admin/pool-events?since=" + (t0 - 1)));
            run.json("tasks.json", cluster.tasks());

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("run_id", run.id);
            summary.put("design", design);
            summary.put("label", config.get("LABEL", ""));
            summary.put("scenario", scenario);
            summary.put("fault_type", fault.equals("halt") ? "controlled process stop of the worker (supervisor restart after DOWN_S)"
                    : "manual network disconnection");
            summary.put("victims", victimIds);
            summary.put("victim_hosts", victimIds.stream().map(urls::get).toList());
            summary.put("concurrent_node_losses", victimIds.size());
            summary.put("declared_tolerance", tolerance);
            summary.put("limit_test", victimIds.size() > tolerance);
            summary.put("parameters", Map.of("rate", rate, "down_s", downS, "before_s", beforeS, "after_s", afterS,
                    "base_books", baseBooks, "ingest_books", ingestBooks));
            summary.put("timeline_ms", relative(timeline, t0));
            summary.put("availability", availability(samples, faultAt, leftAt, recoveredAt, victimIds));
            summary.put("detection_and_takeover", takeover(events, faultAt, victimIds, cluster.get(cluster.gatewayAdmin
                    + "/admin/pool-events?since=" + (t0 - 1)).getAsJsonArray("events")));
            sampler.close();

            // Integrity: documents and updates acknowledged before and during the fault.
            cluster.waitReplicasCaughtUp(600_000);
            Map<String, Object> integrity = Integrity.check(cluster, eventsStart, config.getInt("DOC_REPLICAS", 2));
            run.json("integrity.json", integrity);
            List<Integer> finalIds = new ArrayList<>();
            for (JsonElement t : cluster.tasks()) {
                if (t.getAsJsonObject().get("state").getAsString().equals("INDEXED")) {
                    finalIds.add(t.getAsJsonObject().get("book_id").getAsInt());
                }
            }
            Map<String, Object> equivalence = Equivalence.check(cluster, Reference.forBooks(config, finalIds));
            run.json("equivalence.json", equivalence);
            // Lost posting lists leave a book's metadata in place: only the query check reveals them.
            boolean noLoss = Boolean.TRUE.equals(integrity.get("no_data_loss_observed")) && Boolean.TRUE.equals(equivalence.get("all_equal"));
            summary.put("integrity", Map.of("documents", integrity.get("documents"), "index", integrity.get("index"),
                    "tasks_not_indexed", integrity.get("tasks_not_indexed"), "no_data_loss_observed", noLoss,
                    "query_results_equal_reference", equivalence.get("all_equal")));
            run.json("summary.json", summary);
            String md = markdown(summary);
            run.text("summary.md", md);
            System.out.println(md);
            RunDir.index(config, List.of(run.id, "chaos-" + scenario, design, config.get("LABEL", ""), "", String.valueOf(workers.size()),
                    String.valueOf(t0), run.dir.resolve("summary.json").toString()));
        }
    }

    private static Map<String, Object> relative(Map<String, Object> timeline, long t0) {
        Map<String, Object> r = new LinkedHashMap<>();
        timeline.forEach((k, v) -> r.put(k, ((Number) v).longValue() - t0));
        return r;
    }

    /** Requests before, during and after the fault, and every second in which nothing succeeded. */
    static Map<String, Object> availability(List<Load.Sample> samples, long faultAt, long leftAt, long recoveredAt,
                                            List<String> victims) {
        List<Load.Sample> before = samples.stream().filter(s -> s.sentAtMs() < faultAt).toList();
        List<Load.Sample> during = samples.stream().filter(s -> s.sentAtMs() >= faultAt && s.sentAtMs() < recoveredAt).toList();
        List<Load.Sample> after = samples.stream().filter(s -> s.sentAtMs() >= recoveredAt).toList();
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("before", Load.summarize(before, seconds(before)));
        a.put("during", Load.summarize(during, seconds(during)));
        a.put("after", Load.summarize(after, seconds(after)));
        a.put("failed_requests_total", samples.stream().filter(s -> !s.ok()).count());

        TreeMap<Long, int[]> perSecond = new TreeMap<>();
        for (Load.Sample s : samples) {
            int[] bucket = perSecond.computeIfAbsent((s.sentAtMs() - faultAt) / 1000, k -> new int[2]);
            bucket[s.ok() ? 0 : 1]++;
        }
        List<Long> silent = new ArrayList<>();
        perSecond.forEach((second, counts) -> {
            if (counts[0] == 0 && counts[1] > 0) {
                silent.add(second);
            }
        });
        a.put("seconds_with_no_successful_answer", silent);
        a.put("longest_outage_s", longestRun(silent));
        a.put("continuously_available", samples.stream().allMatch(Load.Sample::ok));
        long firstFail = samples.stream().filter(s -> !s.ok() && s.sentAtMs() >= faultAt).mapToLong(Load.Sample::sentAtMs).min().orElse(-1);
        long lastFail = samples.stream().filter(s -> !s.ok()).mapToLong(Load.Sample::sentAtMs).max().orElse(-1);
        a.put("first_failure_after_fault_ms", firstFail < 0 ? null : firstFail - faultAt);
        a.put("last_failure_after_fault_ms", lastFail < 0 ? null : lastFail - faultAt);
        Map<String, Object> servedAgain = new LinkedHashMap<>();
        for (String victim : victims) {
            long first = samples.stream().filter(s -> victim.equals(s.backend()) && s.sentAtMs() > leftAt).mapToLong(Load.Sample::sentAtMs).min().orElse(-1);
            servedAgain.put(victim, first < 0 ? null : first - faultAt);
        }
        a.put("victim_serves_again_after_fault_ms", servedAgain);
        return a;
    }

    private static double seconds(List<Load.Sample> samples) {
        if (samples.size() < 2) {
            return 1;
        }
        return Math.max(1, (samples.get(samples.size() - 1).sentAtMs() - samples.get(0).sentAtMs()) / 1000.0);
    }

    private static long longestRun(List<Long> seconds) {
        long best = 0;
        long current = 0;
        Long previous = null;
        for (Long s : seconds) {
            current = previous != null && s == previous + 1 ? current + 1 : 1;
            best = Math.max(best, current);
            previous = s;
        }
        return best;
    }

    /** When the failure was detected, when traffic moved away, and which worker took over each released task. */
    static Map<String, Object> takeover(JsonArray events, long faultAt, List<String> victims, JsonArray poolEvents) {
        Map<String, Object> t = new LinkedHashMap<>();
        Map<String, Object> detection = new LinkedHashMap<>();
        for (String victim : victims) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("pool_leave_after_ms", firstEvent(events, "pool_leave", victim, faultAt));
            d.put("declared_dead_after_ms", firstEvent(events, "dead", victim, faultAt));
            d.put("alive_again_after_ms", firstEvent(events, "alive", victim, faultAt));
            d.put("pool_join_after_ms", firstEvent(events, "pool_join", victim, faultAt));
            Long eject = null;
            for (JsonElement e : poolEvents) {
                JsonObject p = e.getAsJsonObject();
                if (victim.equals(text(p, "worker_id")) && p.get("at_ms").getAsLong() >= faultAt
                        && (text(p, "event").equals("eject") || text(p, "event").equals("leave"))) {
                    eject = p.get("at_ms").getAsLong() - faultAt;
                    break;
                }
            }
            d.put("gateway_stops_routing_after_ms", eject);
            detection.put(victim, d);
        }
        t.put("detection", detection);

        List<Map<String, Object>> takeovers = new ArrayList<>();
        Map<Integer, Long> releasedAt = new HashMap<>();
        for (JsonElement e : events) {
            JsonObject ev = e.getAsJsonObject();
            String kind = text(ev, "kind");
            if (kind.equals("released") && !ev.get("book_id").isJsonNull()) {
                releasedAt.put(ev.get("book_id").getAsInt(), ev.get("at").getAsLong());
            } else if (kind.startsWith("claim_") && !ev.get("book_id").isJsonNull()) {
                int book = ev.get("book_id").getAsInt();
                Long released = releasedAt.remove(book);
                if (released != null) {
                    takeovers.add(Map.of("book_id", book, "task", kind.substring("claim_".length()), "new_worker", text(ev, "worker_id"),
                            "released_after_fault_ms", released - faultAt, "claimed_after_fault_ms", ev.get("at").getAsLong() - faultAt));
                }
            }
        }
        t.put("tasks_taken_over", takeovers);
        t.put("released_never_reclaimed", releasedAt.keySet());
        Map<String, Integer> kinds = new LinkedHashMap<>();
        for (JsonElement e : events) {
            kinds.merge(text(e.getAsJsonObject(), "kind"), 1, Integer::sum);
        }
        t.put("event_counts", kinds);
        return t;
    }

    private static Long firstEvent(JsonArray events, String kind, String worker, long after) {
        for (JsonElement e : events) {
            JsonObject ev = e.getAsJsonObject();
            if (kind.equals(text(ev, "kind")) && worker.equals(text(ev, "worker_id")) && ev.get("at").getAsLong() >= after) {
                return ev.get("at").getAsLong() - after;
            }
        }
        return null;
    }

    private static String text(JsonObject o, String name) {
        JsonElement v = o.get(name);
        return v == null || v.isJsonNull() ? "" : v.getAsString();
    }

    @SuppressWarnings("unchecked")
    static String markdown(Map<String, Object> s) {
        Map<String, Object> a = (Map<String, Object>) s.get("availability");
        StringBuilder md = new StringBuilder("# Fault test " + s.get("run_id") + "\n\n");
        md.append("Design **").append(s.get("design")).append("**, scenario **").append(s.get("scenario")).append("** (")
                .append(s.get("concurrent_node_losses")).append(" concurrent node loss(es), declared tolerance ").append(s.get("declared_tolerance"))
                .append(Boolean.TRUE.equals(s.get("limit_test")) ? ", **limit test**" : "").append("). Fault: ").append(s.get("fault_type"))
                .append(". Victims: ").append(s.get("victims")).append(".\n\n");
        md.append("Timeline (ms from the start of the load): ").append(s.get("timeline_ms")).append("\n\n");
        md.append("## Availability\n\n| Window | requests | successful | errors | timeouts | qps | mean ms | p95 ms | max ms |\n|---|---|---|---|---|---|---|---|---|\n");
        for (String window : List.of("before", "during", "after")) {
            Map<String, Object> w = (Map<String, Object>) a.get(window);
            md.append("| ").append(window).append(" | ").append(w.get("requests")).append(" | ").append(w.get("successful")).append(" | ")
                    .append(w.get("errors")).append(" | ").append(w.get("timeouts")).append(" | ").append(w.get("qps")).append(" | ")
                    .append(w.get("mean_ms")).append(" | ").append(w.get("p95_ms")).append(" | ").append(w.get("max_ms")).append(" |\n");
        }
        md.append("\nContinuously available: **").append(a.get("continuously_available")).append("**; failed requests ")
                .append(a.get("failed_requests_total")).append("; longest period with no successful answer ").append(a.get("longest_outage_s"))
                .append(" s; victims serve again after ").append(a.get("victim_serves_again_after_fault_ms")).append(" ms.\n\n");
        md.append("## Detection and takeover\n\n").append(((Map<String, Object>) s.get("detection_and_takeover")).get("detection")).append("\n\n");
        md.append("Tasks taken over: ").append(((List<?>) ((Map<String, Object>) s.get("detection_and_takeover")).get("tasks_taken_over")).size())
                .append(" (details in summary.json).\n\n");
        md.append("## Integrity\n\n").append(s.get("integrity")).append("\n");
        return md.toString();
    }
}
