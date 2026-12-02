package com.calima.search.tools;

import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.calima.search.common.Json;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** The runner's view of a deployed cluster: its coordinator, its gateway and its workers. */
final class Cluster {

    final String coordinator;
    final String gateway;
    final String gatewayAdmin;
    final String adminToken;
    final Http http = new Http(Duration.ofSeconds(2));

    Cluster(Config config) {
        this.coordinator = config.get("COORDINATOR_URL", "http://localhost:7000");
        this.gateway = config.get("GATEWAY_URL", "http://localhost:8080");
        this.gatewayAdmin = config.get("GATEWAY_ADMIN_URL", "http://localhost:8081");
        this.adminToken = config.get("ADMIN_TOKEN", "calima-lab");
    }

    JsonObject get(String url) throws IOException, InterruptedException {
        Http.Response response = http.get(url, Duration.ofSeconds(30));
        if (response.status() / 100 != 2 || response.json() == null) {
            throw new IOException("GET " + url + " answered " + response.status() + ": " + response.text());
        }
        return response.json();
    }

    JsonObject post(String url, Object body) throws IOException, InterruptedException {
        Http.Response response = http.postJson(url, body, Duration.ofSeconds(60));
        if (response.status() / 100 != 2) {
            throw new IOException("POST " + url + " answered " + response.status() + ": " + response.text());
        }
        return response.json();
    }

    JsonObject adminPost(String url) throws IOException, InterruptedException {
        Http.Response response = http.post(url, Duration.ofSeconds(60), "X-Admin-Token", adminToken);
        if (response.status() / 100 != 2) {
            throw new IOException("POST " + url + " answered " + response.status() + ": " + response.text());
        }
        return response.json();
    }

    String design() throws IOException, InterruptedException {
        return get(coordinator + "/status").get("design").getAsString();
    }

    List<JsonObject> workers() throws IOException, InterruptedException {
        List<JsonObject> list = new ArrayList<>();
        for (JsonElement w : get(coordinator + "/workers").getAsJsonArray("workers")) {
            list.add(w.getAsJsonObject());
        }
        return list;
    }

    List<JsonObject> aliveWorkers() throws IOException, InterruptedException {
        return workers().stream().filter(w -> w.get("alive").getAsBoolean()).toList();
    }

    List<JsonObject> searchPool() throws IOException, InterruptedException {
        List<JsonObject> list = new ArrayList<>();
        for (JsonElement w : get(coordinator + "/registry/search").getAsJsonArray("backends")) {
            list.add(w.getAsJsonObject());
        }
        return list;
    }

    JsonObject summary() throws IOException, InterruptedException {
        return get(coordinator + "/tasks/summary");
    }

    JsonArray tasks() throws IOException, InterruptedException {
        return get(coordinator + "/tasks/export").getAsJsonArray("tasks");
    }

    JsonArray events(long after) throws IOException, InterruptedException {
        JsonArray all = new JsonArray();
        long last = after;
        while (true) {
            JsonArray page = get(coordinator + "/events?after=" + last + "&limit=5000").getAsJsonArray("events");
            all.addAll(page);
            if (page.size() < 5000) {
                return all;
            }
            last = page.get(page.size() - 1).getAsJsonObject().get("id").getAsLong();
        }
    }

    long lastEventId() throws IOException, InterruptedException {
        JsonArray events = events(0);
        return events.isEmpty() ? 0 : events.get(events.size() - 1).getAsJsonObject().get("id").getAsLong();
    }

    void submit(List<Integer> ids) throws IOException, InterruptedException {
        for (int from = 0; from < ids.size(); from += 50_000) {
            post(coordinator + "/tasks", Map.of("book_ids", ids.subList(from, Math.min(from + 50_000, ids.size()))));
        }
    }

    void submitCommand(Config config) throws Exception {
        int from = config.getInt("FROM", 1);
        int to = config.getInt("TO", config.getInt("BOOKS", 100));
        JsonObject answer = post(coordinator + "/tasks", Map.of("from", from, "to", to));
        System.out.println(Json.GSON.toJson(answer));
    }

    /** Clears every task, the index log, each node's datalake and each index; then waits for readiness. */
    void resetAll(boolean verbose) throws Exception {
        adminPost(coordinator + "/admin/reset");
        boolean clusterIndexCleared = false;
        for (JsonObject worker : aliveWorkers()) {
            String scope = clusterIndexCleared ? "local" : "cluster";
            adminPost(worker.get("url").getAsString() + "/internal/admin/reset?scope=" + scope);
            clusterIndexCleared = true;
            if (verbose) {
                System.out.println("  reset " + worker.get("worker_id").getAsString());
            }
        }
        waitFor("search replicas ready after the reset", 120_000, () -> {
            try {
                return !searchPool().isEmpty();
            } catch (Exception e) {
                return false;
            }
        });
        if (verbose) {
            System.out.println("Cluster reset: no tasks, empty datalakes and indexes, " + searchPool().size() + " search backends ready");
        }
    }

    void changeRoles(String workerId, List<String> roles) throws Exception {
        if (workerId == null || roles.isEmpty()) {
            throw new IllegalArgumentException("Give WORKER=<id> and ROLES=ingest,index,search");
        }
        setRoles(workerId, roles);
        System.out.println("Roles of " + workerId + " are now " + roles);
    }

    void setRoles(String workerId, List<String> roles) throws IOException, InterruptedException {
        Http.Response response = http.postJson(coordinator + "/workers/" + workerId + "/roles", Map.of("roles", roles),
                Duration.ofSeconds(10), "X-Admin-Token", adminToken);
        if (response.status() != 200) {
            throw new IOException("Roles of " + workerId + ": " + response.status() + " " + response.text());
        }
    }

    void halt(String workerUrl, long downMs) {
        try {
            http.post(workerUrl + "/internal/admin/halt?down_ms=" + downMs, Duration.ofSeconds(3), "X-Admin-Token", adminToken);
        } catch (Exception e) {
            // The process stops while answering; a broken connection is expected.
        }
    }

    /** Waits until every submitted task is INDEXED or FAILED. */
    JsonObject waitPipeline(long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        JsonObject summary;
        while (true) {
            summary = summary();
            JsonObject states = summary.getAsJsonObject("states");
            long open = states.get("PENDING").getAsLong() + states.get("INGESTED").getAsLong();
            if (open == 0 || System.currentTimeMillis() > deadline) {
                return summary;
            }
            Thread.sleep(250);
        }
    }

    /** Waits until every search replica has the whole published index (design A) or is ready (B). */
    void waitReplicasCaughtUp(long timeoutMs) throws Exception {
        waitFor("search replicas caught up", timeoutMs, () -> {
            try {
                long head = summary().get("index_log_head").getAsLong();
                List<JsonObject> pool = searchPool();
                if (pool.isEmpty()) {
                    return false;
                }
                for (JsonObject worker : workers()) {
                    if (!worker.get("in_search_pool").getAsBoolean() || worker.get("health").isJsonNull()) {
                        continue;
                    }
                    JsonObject health = worker.getAsJsonObject("health");
                    if ("A".equals(health.get("design").getAsString()) && health.get("index_version").getAsLong() < head) {
                        return false;
                    }
                }
                return true;
            } catch (Exception e) {
                return false;
            }
        });
    }

    static void waitFor(String what, long timeoutMs, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("Timed out waiting for: " + what);
            }
            Thread.sleep(200);
        }
    }

    /** Offset of a server's clock from this machine's, estimated from one request (server minus local). */
    long clockOffset(String statusUrl) {
        try {
            long before = System.currentTimeMillis();
            JsonObject status = get(statusUrl);
            long after = System.currentTimeMillis();
            return status.has("now_ms") ? status.get("now_ms").getAsLong() - (before + after) / 2 : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    Map<String, Object> environment() throws Exception {
        Map<String, Object> env = new LinkedHashMap<>();
        env.put("coordinator", get(coordinator + "/status"));
        env.put("coordinator_clock_offset_ms", clockOffset(coordinator + "/status"));
        try {
            env.put("gateway", get(gateway + "/status"));
            env.put("gateway_pool", get(gatewayAdmin + "/admin/pool"));
        } catch (IOException e) {
            env.put("gateway", "unreachable: " + e.getMessage());
        }
        // Only workers that are up count: a stopped one stays registered as dead, but it is not part of this configuration.
        List<Map<String, Object>> workers = new ArrayList<>();
        for (JsonObject worker : aliveWorkers()) {
            Map<String, Object> w = new LinkedHashMap<>();
            w.put("worker_id", worker.get("worker_id").getAsString());
            w.put("url", worker.get("url").getAsString());
            w.put("hostname", worker.get("hostname"));
            w.put("alive", worker.get("alive").getAsBoolean());
            w.put("roles", worker.get("roles"));
            w.put("registration", worker.get("registration"));
            JsonElement health = worker.get("health");
            if (health != null && health.isJsonObject()) {
                w.put("threads", health.getAsJsonObject().get("threads"));
                w.put("metrics", health.getAsJsonObject().get("metrics"));
            }
            workers.add(w);
        }
        env.put("workers", workers);
        Map<String, Object> runner = new LinkedHashMap<>();
        runner.put("hostname", com.calima.search.common.Hosts.hostname());
        runner.put("java", System.getProperty("java.version"));
        runner.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        runner.put("cores", Runtime.getRuntime().availableProcessors());
        env.put("runner", runner);
        long hosts = workers.stream().map(w -> String.valueOf(((JsonObject) w.get("registration")).get("host"))).distinct().count();
        env.put("physical_hosts_with_workers", hosts);
        env.put("worker_processes", workers.size());
        return env;
    }

    void printStatus() throws Exception {
        System.out.println("Coordinator " + coordinator + ": design " + design());
        System.out.printf("%-22s %-22s %-24s %-6s %-6s %-8s %s%n", "worker", "url", "roles", "alive", "pool", "version", "readiness");
        for (JsonObject w : workers()) {
            JsonElement health = w.get("health");
            String version = "";
            String reason = "";
            if (health != null && health.isJsonObject()) {
                version = health.getAsJsonObject().get("index_version").getAsString();
                reason = health.getAsJsonObject().get("search_reason").getAsString();
            }
            System.out.printf("%-22s %-22s %-24s %-6s %-6s %-8s %s%n", w.get("worker_id").getAsString(), w.get("url").getAsString(),
                    w.get("roles"), w.get("alive").getAsBoolean(), w.get("in_search_pool").getAsBoolean(), version, reason);
        }
        System.out.println("Tasks: " + summary().getAsJsonObject("states"));
        try {
            System.out.println("Gateway pool: " + get(gatewayAdmin + "/admin/pool").getAsJsonArray("backends"));
        } catch (IOException e) {
            System.out.println("Gateway admin unreachable at " + gatewayAdmin);
        }
    }
}
