package com.calima.search.tools;

import com.calima.search.common.Config;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.BufferedWriter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The discovery and routing trace: under steady search traffic, one search instance joins the
 * pool, another becomes unavailable and leaves it, and that one recovers and serves traffic again.
 * For each step it records when the change happened, when the registry's health checks saw it,
 * when the gateway's routing table changed, and the first or last request the instance served.
 *
 * <p>The joining instance is a worker that receives the search role at run time ({@code JOINER});
 * the failing one is stopped with a controlled process stop and restarted by its supervisor after
 * {@code DOWN_S} seconds ({@code VICTIM}).
 */
final class Trace {

    private Trace() {
    }

    static void run(Config config) throws Exception {
        Cluster cluster = new Cluster(config);
        String design = cluster.design();
        RunDir run = RunDir.create(config, "trace", design);
        List<String> queries = Load.queries(java.nio.file.Path.of(config.get("QUERIES", "workload/queries.txt")));
        List<JsonObject> workers = new ArrayList<>(cluster.aliveWorkers());
        if (workers.size() < 2) {
            throw new IllegalStateException("The trace needs at least two workers");
        }
        workers.sort(Comparator.comparing(w -> w.get("worker_id").getAsString()));
        String joiner = config.get("JOINER", workers.get(0).get("worker_id").getAsString());
        String victim = config.get("VICTIM", workers.get(workers.size() - 1).get("worker_id").getAsString());
        if (joiner.equals(victim)) {
            throw new IllegalArgumentException("JOINER and VICTIM must be different workers");
        }
        String victimUrl = url(workers, victim);
        List<String> joinerRoles = roles(workers, joiner);
        long downMs = config.getInt("DOWN_S", 20) * 1000L;
        long eventsStart = cluster.lastEventId();
        long t0 = System.currentTimeMillis();
        Map<String, Object> steps = new LinkedHashMap<>();
        Load.OpenLoop load = new Load.OpenLoop(cluster.gateway, queries, config.getInt("RATE", 20), 7);
        try {
            // Step 0: the joiner starts without the search role.
            List<String> without = new ArrayList<>(joinerRoles);
            without.remove("search");
            cluster.setRoles(joiner, without.isEmpty() ? List.of("ingest") : without);
            Cluster.waitFor("joiner out of the pool", 30_000, () -> !inPool(cluster, joiner));
            Thread.sleep(3000);

            // Step 1: a new search instance joins.
            long join = System.currentTimeMillis();
            List<String> with = new ArrayList<>(without);
            with.add("search");
            cluster.setRoles(joiner, with);
            long registryJoin = waitUntil(() -> inPool(cluster, joiner), 120_000);
            long gatewayJoin = waitUntil(() -> inGateway(cluster, joiner), 30_000);
            long served = waitUntil(() -> load.samples.stream().anyMatch(s -> joiner.equals(s.backend()) && s.sentAtMs() >= join), 30_000);
            steps.put("join", Map.of("worker", joiner, "search_role_assigned_at", join, "registry_ready_after_ms", registryJoin - join,
                    "gateway_routes_after_ms", gatewayJoin - join, "first_request_served_after_ms", served - join));
            Thread.sleep(5000);

            // Step 2: an instance becomes unavailable.
            long fault = System.currentTimeMillis();
            cluster.halt(victimUrl, downMs);
            long registryLeave = waitUntil(() -> !inPool(cluster, victim), 60_000);
            long gatewayLeave = waitUntil(() -> !inGateway(cluster, victim) || ejected(cluster, victim), 60_000);
            long lastServed = load.samples.stream().filter(s -> victim.equals(s.backend())).mapToLong(Load.Sample::sentAtMs).max().orElse(0);
            steps.put("leave", Map.of("worker", victim, "stopped_at", fault, "registry_removed_after_ms", registryLeave - fault,
                    "gateway_stops_routing_after_ms", gatewayLeave - fault, "last_request_served_ms_before_stop", fault - lastServed));

            // Step 3: it recovers and serves again.
            long registryBack = waitUntil(() -> inPool(cluster, victim), downMs + 180_000);
            long gatewayBack = waitUntil(() -> inGateway(cluster, victim) && !ejected(cluster, victim), 60_000);
            long servedAgain = waitUntil(() -> load.samples.stream().anyMatch(s -> victim.equals(s.backend()) && s.sentAtMs() > registryBack - 1000), 60_000);
            steps.put("recover", Map.of("worker", victim, "planned_restart_after_ms", downMs, "registry_ready_after_ms", registryBack - fault,
                    "gateway_routes_after_ms", gatewayBack - fault, "first_request_served_after_ms", servedAgain - fault));
            Thread.sleep(5000);
        } finally {
            load.close();
            cluster.setRoles(joiner, joinerRoles);
        }

        List<Load.Sample> samples = new ArrayList<>(load.samples);
        samples.sort(Comparator.comparingLong(Load.Sample::sentAtMs));
        try (BufferedWriter writer = run.csv("requests.csv", Load.CSV_HEADER)) {
            Load.write(writer, "trace", samples);
        }
        run.json("events.json", cluster.events(eventsStart));
        run.json("gateway_pool_events.json", cluster.get(cluster.gatewayAdmin + "/admin/pool-events?since=" + (t0 - 1)));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("run_id", run.id);
        summary.put("design", design);
        summary.put("steps", steps);
        summary.put("requests", Load.summarize(samples, (samples.get(samples.size() - 1).sentAtMs() - t0) / 1000.0));
        summary.put("failed_requests", samples.stream().filter(s -> !s.ok()).map(s -> s.sentAtMs() + ":" + s.error()).limit(50).toList());
        run.json("summary.json", summary);
        StringBuilder md = new StringBuilder("# Discovery and routing trace, run " + run.id + "\n\n");
        md.append("Search traffic at ").append(config.getInt("RATE", 20)).append(" requests/s through the gateway during the whole trace. ")
                .append("Times are in milliseconds from the step's action.\n\n");
        steps.forEach((step, values) -> md.append("- **").append(step).append("**: ").append(values).append('\n'));
        md.append("\nRequests: ").append(summary.get("requests")).append('\n');
        run.text("trace.md", md.toString());
        System.out.println(md);
        RunDir.index(config, List.of(run.id, "trace", design, config.get("LABEL", ""), "", String.valueOf(workers.size()),
                String.valueOf(t0), run.dir.resolve("trace.md").toString()));
    }

    private static long waitUntil(java.util.function.BooleanSupplier condition, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                return -1;
            }
            Thread.sleep(50);
        }
        return System.currentTimeMillis();
    }

    static boolean inPool(Cluster cluster, String workerId) {
        try {
            return cluster.searchPool().stream().anyMatch(w -> w.get("worker_id").getAsString().equals(workerId));
        } catch (Exception e) {
            return false;
        }
    }

    static boolean inGateway(Cluster cluster, String workerId) {
        try {
            for (JsonElement b : cluster.get(cluster.gatewayAdmin + "/admin/pool").getAsJsonArray("backends")) {
                if (b.getAsJsonObject().get("worker_id").getAsString().equals(workerId)) {
                    return true;
                }
            }
        } catch (Exception e) {
            // treated as absent
        }
        return false;
    }

    static boolean ejected(Cluster cluster, String workerId) {
        try {
            for (JsonElement b : cluster.get(cluster.gatewayAdmin + "/admin/pool").getAsJsonArray("backends")) {
                JsonObject backend = b.getAsJsonObject();
                if (backend.get("worker_id").getAsString().equals(workerId)) {
                    return backend.get("ejected").getAsBoolean();
                }
            }
        } catch (Exception e) {
            // treated as not ejected
        }
        return false;
    }

    static String url(List<JsonObject> workers, String id) {
        return workers.stream().filter(w -> w.get("worker_id").getAsString().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No worker " + id)).get("url").getAsString();
    }

    static List<String> roles(List<JsonObject> workers, String id) {
        List<String> roles = new ArrayList<>();
        workers.stream().filter(w -> w.get("worker_id").getAsString().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No worker " + id)).getAsJsonArray("roles")
                .forEach(r -> roles.add(r.getAsString()));
        return roles;
    }
}
