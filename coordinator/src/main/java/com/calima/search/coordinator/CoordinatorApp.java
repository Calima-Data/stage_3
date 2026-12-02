package com.calima.search.coordinator;

import com.calima.search.common.ApiException;
import com.calima.search.common.BookIds;
import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.calima.search.common.HttpServers;
import com.calima.search.common.Json;
import com.calima.search.common.Sqlite;
import com.calima.search.common.SystemMetrics;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.javalin.Javalin;
import io.javalin.http.Context;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The coordinator: the cluster's supporting infrastructure, not an application worker. It holds the
 * work queue, the service registry with its health checks, and (design A) the index log. It never
 * downloads, indexes or searches a book itself.
 *
 * <p>It is the one component every design still depends on: while it is down, searches continue
 * (gateways keep their last routing table and replicas their index), but no new work is handed out
 * and the routing table no longer changes. See docs/DECISIONS.md.
 */
public final class CoordinatorApp {

    private static final Logger LOG = LoggerFactory.getLogger(CoordinatorApp.class);

    /** The running coordinator, so that tests can stop it. */
    public record Running(Javalin server, Registry registry, TaskStore store) {
        public void stop() {
            registry.stop();
            server.stop();
        }
    }

    private CoordinatorApp() {
    }

    public static void main(String[] args) throws SQLException {
        Config config = Config.load(args);
        Running running = create(config);
        running.server().start(config.getInt("PORT", 7000));
        running.registry().start();
        LOG.info("Coordinator for design {} listening on port {}", config.get("DESIGN", "?"), config.getInt("PORT", 7000));
    }

    public static Running create(Config config) throws SQLException {
        SystemMetrics.start();
        Path dataDir = Path.of(config.get("DATA_DIR", "data/coordinator"));
        Sqlite db = Sqlite.writer(dataDir.resolve("coordinator.db"), 8, config.getInt("SQLITE_BUSY_TIMEOUT_MS", 10_000),
                config.get("SQLITE_SYNCHRONOUS", "NORMAL"));
        TaskStore store = new TaskStore(db, config.getInt("TASK_LEASE_MS", 120_000), config.getInt("MAX_ATTEMPTS", 8),
                config.getInt("RETRY_BASE_MS", 500), config.getInt("RETRY_MAX_MS", 10_000));
        String design = config.get("DESIGN", "A");
        String adminToken = config.get("ADMIN_TOKEN", "calima-lab");
        int docReplicas = config.getInt("DOC_REPLICAS", 2);
        Http http = new Http();

        Registry registry = new Registry(config.getInt("CHECK_INTERVAL_MS", 1000), config.getInt("CHECK_TIMEOUT_MS", 1500),
                config.getInt("FAIL_THRESHOLD", 2), config.getInt("DEAD_THRESHOLD", 3), new Registry.Listener() {
            @Override
            public void dead(Registry.Worker worker, long now) {
                try {
                    List<Integer> released = store.releaseClaimsOf(worker.id(), now);
                    if (!released.isEmpty()) {
                        LOG.warn("Released the claims of {} on books {}", worker.id(), released);
                    }
                } catch (SQLException e) {
                    LOG.error("Could not release the claims of {}", worker.id(), e);
                }
            }

            @Override
            public void event(long now, String kind, String workerId, String detail) {
                try {
                    store.event(now, kind, workerId, detail);
                } catch (SQLException e) {
                    LOG.warn("Could not record event {} of {}: {}", kind, workerId, e.toString());
                }
            }
        });

        Javalin app = HttpServers.create(config, "coordinator", () -> {
            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("design", design);
            extra.put("now_ms", System.currentTimeMillis());
            extra.put("doc_replicas", docReplicas);
            extra.put("metrics", SystemMetrics.snapshot());
            return extra;
        });
        app.events(event -> event.serverStopped(db::close));

        // ---------------------------------------------------------------- registry and discovery
        app.post("/workers/register", ctx -> {
            JsonObject body = body(ctx);
            if (!body.has("worker_id") || !body.has("url")) {
                throw new ApiException(400, "invalid_body", "worker_id and url are required");
            }
            String workerDesign = body.has("design") ? body.get("design").getAsString() : design;
            if (!design.equalsIgnoreCase(workerDesign)) {
                throw new ApiException(409, "design_mismatch", "This coordinator runs design " + design
                        + "; the worker was started for design " + workerDesign);
            }
            Registry.Worker worker = registry.register(body, System.currentTimeMillis());
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("worker_id", worker.id());
            answer.put("design", design);
            answer.put("hazelcast_members", registry.hazelcastMembers());
            Json.respond(ctx, 200, answer);
        });
        app.get("/workers", ctx -> Json.respond(ctx, 200, Map.of("now_ms", System.currentTimeMillis(), "workers", registry.describeAll())));
        app.get("/registry/search", ctx -> {
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("now_ms", System.currentTimeMillis());
            answer.put("changed_at", registry.poolChangedAt());
            answer.put("backends", registry.searchPool());
            Json.respond(ctx, 200, answer);
        });
        app.get("/registry/hazelcast", ctx -> Json.respond(ctx, 200, Map.of("members", registry.hazelcastMembers())));
        // Role reassignment: recorded here and applied by the worker itself, without a restart.
        app.post("/workers/{id}/roles", ctx -> {
            requireAdmin(ctx, adminToken);
            Registry.Worker worker = registry.get(ctx.pathParam("id"));
            if (worker == null) {
                throw new ApiException(404, "unknown_worker", "No worker " + ctx.pathParam("id"));
            }
            Http.Response response = http.put(worker.url() + "/internal/admin/roles", ctx.bodyAsBytes(), Duration.ofSeconds(5),
                    "Content-Type", "application/json", "X-Admin-Token", adminToken);
            store.event(System.currentTimeMillis(), "roles", worker.id(), ctx.body());
            ctx.status(response.status()).contentType("application/json").result(response.body());
        });

        // ---------------------------------------------------------------- work queue
        app.post("/tasks", ctx -> {
            List<Integer> ids = BookIds.parse(ctx.body());
            int added = store.enqueue(ids, System.currentTimeMillis());
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("requested", ids.size());
            answer.put("enqueued", added);
            answer.put("already_known", ids.size() - added);
            Json.respond(ctx, 202, answer);
        });
        app.post("/tasks/claim", ctx -> {
            JsonObject body = body(ctx);
            String workerId = required(body, "worker_id");
            String type = required(body, "type");
            if (!type.equals("ingest") && !type.equals("index")) {
                throw new ApiException(400, "invalid_type", "type must be ingest or index");
            }
            Registry.Worker worker = registry.get(workerId);
            if (worker == null) {
                throw new ApiException(404, "unknown_worker", "Register before claiming work");
            }
            TaskStore.Claim claim = store.claim(type, workerId, System.currentTimeMillis());
            if (claim == null) {
                ctx.status(204);
                return;
            }
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("book_id", claim.bookId());
            answer.put("token", claim.token());
            answer.put("type", type);
            answer.put("attempt", claim.attempts() + 1);
            if (type.equals("ingest")) {
                List<Map<String, Object>> targets = new ArrayList<>();
                for (Registry.Worker target : registry.replicaTargets(workerId, docReplicas - 1)) {
                    targets.add(Map.of("worker_id", target.id(), "url", target.url()));
                }
                answer.put("replica_targets", targets);
            } else {
                answer.put("sha256", claim.sha256());
                answer.put("header_bytes", claim.headerBytes());
                answer.put("body_bytes", claim.bodyBytes());
                answer.put("holders", holders(registry, claim.holders()));
            }
            Json.respond(ctx, 200, answer);
        });
        app.post("/tasks/{book_id}/ingested", ctx -> {
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            JsonObject body = body(ctx);
            List<String> holders = new ArrayList<>();
            body.getAsJsonArray("holders").forEach(h -> holders.add(h.getAsString()));
            TaskStore.Outcome outcome = store.ingested(bookId, required(body, "worker_id"), required(body, "token"),
                    required(body, "sha256"), body.get("header_bytes").getAsLong(), body.get("body_bytes").getAsLong(), holders,
                    System.currentTimeMillis());
            completion(ctx, bookId, outcome, Map.of());
        });
        app.post("/tasks/{book_id}/indexed", ctx -> {
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            JsonObject body = body(ctx);
            TaskStore.IndexOutcome outcome = store.indexed(bookId, required(body, "worker_id"), required(body, "token"),
                    body.get("postings").getAsInt(), body.get("words").getAsInt(), body.get("version").getAsLong(),
                    System.currentTimeMillis());
            completion(ctx, bookId, outcome.outcome(), Map.of("version", outcome.version()));
        });
        app.post("/tasks/{book_id}/failed", ctx -> {
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            JsonObject body = body(ctx);
            TaskStore.Outcome outcome = store.failed(bookId, required(body, "worker_id"), required(body, "token"),
                    required(body, "error"), body.has("retryable") && body.get("retryable").getAsBoolean(),
                    System.currentTimeMillis());
            completion(ctx, bookId, outcome, Map.of());
        });
        app.post("/tasks/{book_id}/retry", ctx -> {
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            if (!store.retryFailed(bookId, System.currentTimeMillis())) {
                throw new ApiException(409, "task_not_failed", "Book " + bookId + " is not in state FAILED");
            }
            Json.respond(ctx, 202, Map.of("book_id", bookId));
        });
        app.post("/tasks/requeue-index", ctx -> {
            requireAdmin(ctx, adminToken);
            JsonObject body = body(ctx);
            List<Integer> ids = null;
            if (body.has("book_ids")) {
                ids = new ArrayList<>();
                for (JsonElement id : body.getAsJsonArray("book_ids")) {
                    ids.add(id.getAsInt());
                }
            }
            Json.respond(ctx, 200, Map.of("requeued", store.requeueIndex(ids, System.currentTimeMillis())));
        });
        app.get("/tasks/summary", ctx -> Json.respond(ctx, 200, store.summary()));
        app.get("/tasks/export", ctx -> Json.respond(ctx, 200, Map.of("now_ms", System.currentTimeMillis(), "tasks", store.export())));
        app.get("/tasks/{book_id}", ctx -> {
            Map<String, Object> task = store.describe(HttpServers.bookId(ctx.pathParam("book_id")));
            if (task == null) {
                throw new ApiException(404, "task_not_found", "Book " + ctx.pathParam("book_id") + " was never submitted");
            }
            Json.respond(ctx, 200, task);
        });

        // ---------------------------------------------------------------- index log (design A)
        app.post("/index-log", ctx -> {
            JsonObject body = body(ctx);
            int bookId = body.get("book_id").getAsInt();
            byte[] payload = Base64.getDecoder().decode(required(body, "payload"));
            TaskStore.IndexOutcome outcome = store.appendToLog(bookId, required(body, "worker_id"), required(body, "token"),
                    required(body, "sha256"), body.get("postings").getAsInt(), body.get("words").getAsInt(), payload,
                    System.currentTimeMillis());
            completion(ctx, bookId, outcome.outcome(), Map.of("version", outcome.version()));
        });
        app.get("/index-log", ctx -> {
            long after = Long.parseLong(ctx.queryParamAsClass("after", String.class).getOrDefault("0"));
            long maxBytes = Long.parseLong(ctx.queryParamAsClass("max_bytes", String.class).getOrDefault("8000000"));
            TaskStore.LogBatch batch = store.logAfter(after, maxBytes, System.currentTimeMillis());
            List<Map<String, Object>> entries = new ArrayList<>(batch.entries().size());
            Base64.Encoder encoder = Base64.getEncoder();
            for (TaskStore.LogEntry entry : batch.entries()) {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("version", entry.version());
                e.put("book_id", entry.bookId());
                e.put("sha256", entry.sha256());
                e.put("created_at", entry.createdAt());
                e.put("payload", encoder.encodeToString(entry.payload()));
                entries.add(e);
            }
            Map<String, Object> answer = new LinkedHashMap<>();
            answer.put("head", batch.head());
            answer.put("next_age_ms", batch.nextAgeMs());
            answer.put("entries", entries);
            Json.respond(ctx, 200, answer);
        });

        // ---------------------------------------------------------------- evidence and operations
        app.get("/events", ctx -> {
            long after = Long.parseLong(ctx.queryParamAsClass("after", String.class).getOrDefault("0"));
            int limit = Integer.parseInt(ctx.queryParamAsClass("limit", String.class).getOrDefault("1000"));
            Json.respond(ctx, 200, Map.of("events", store.events(after, limit)));
        });
        app.get("/evidence/matrix", ctx -> Json.respond(ctx, 200, matrix(registry, store)));
        app.post("/admin/reset", ctx -> {
            requireAdmin(ctx, adminToken);
            store.reset();
            store.event(System.currentTimeMillis(), "reset", null, "operator");
            Json.respond(ctx, 200, Map.of("reset", true));
        });
        return new Running(app, registry, store);
    }

    /** The node-by-task matrix: for each worker, one ingestion, one indexing and one search it performed. */
    static Map<String, Object> matrix(Registry registry, TaskStore store) throws SQLException {
        Map<String, Map<String, Object>> ingests = store.lastOperationByWorker("ingested");
        Map<String, Map<String, Object>> indexes = store.lastOperationByWorker("indexed");
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Registry.Worker worker : registry.all()) {
            Map<String, Object> row = new LinkedHashMap<>();
            Map<String, Object> d = worker.describe();
            row.put("worker_id", worker.id());
            row.put("host", d.get("host"));
            row.put("hostname", d.get("hostname"));
            row.put("roles", d.get("roles"));
            row.put("ingest", operation(ingests.get(worker.id())));
            row.put("index", operation(indexes.get(worker.id())));
            JsonObject health = (JsonObject) d.get("health");
            Map<String, Object> search = new LinkedHashMap<>();
            if (health != null && health.has("counters")) {
                JsonObject counters = health.getAsJsonObject("counters");
                search.put("searches_served", counters.get("searches_served").getAsLong());
                JsonElement lastId = counters.get("last_search_request_id");
                search.put("request_id", lastId == null || lastId.isJsonNull() ? null : lastId.getAsString());
            }
            row.put("search", search);
            rows.add(row);
        }
        return Map.of("generated_at", System.currentTimeMillis(), "workers", rows);
    }

    private static Map<String, Object> operation(Map<String, Object> event) {
        if (event == null) {
            return null;
        }
        Map<String, Object> op = new LinkedHashMap<>();
        op.put("book_id", event.get("book_id"));
        op.put("task_token", event.get("token"));
        op.put("at", event.get("at"));
        op.put("event_id", event.get("id"));
        return op;
    }

    private static List<Map<String, Object>> holders(Registry registry, String holders) {
        List<Map<String, Object>> alive = new ArrayList<>();
        List<Map<String, Object>> others = new ArrayList<>();
        if (holders != null) {
            for (String id : holders.split(",")) {
                Registry.Worker worker = registry.get(id);
                Map<String, Object> holder = new LinkedHashMap<>();
                holder.put("worker_id", id);
                holder.put("url", worker == null ? null : worker.url());
                holder.put("alive", worker != null && worker.alive());
                (worker != null && worker.alive() ? alive : others).add(holder);
            }
        }
        alive.addAll(others);
        return alive;
    }

    private static void completion(Context ctx, int bookId, TaskStore.Outcome outcome, Map<String, Object> extra) {
        if (outcome == TaskStore.Outcome.STALE) {
            throw new ApiException(409, "stale_claim", "Book " + bookId + ": this claim is no longer the current one");
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("book_id", bookId);
        answer.put("recorded", outcome == TaskStore.Outcome.RECORDED ? "new" : "duplicate");
        answer.putAll(extra);
        Json.respond(ctx, 200, answer);
    }

    private static JsonObject body(Context ctx) {
        try {
            JsonElement element = JsonParser.parseString(ctx.body());
            if (element.isJsonObject()) {
                return element.getAsJsonObject();
            }
        } catch (RuntimeException e) {
            // reported below
        }
        throw new ApiException(400, "invalid_body", "Expected a JSON object");
    }

    private static String required(JsonObject body, String name) {
        JsonElement value = body.get(name);
        if (value == null || value.isJsonNull() || value.getAsString().isBlank()) {
            throw new ApiException(400, "invalid_body", name + " is required");
        }
        return value.getAsString();
    }

    private static void requireAdmin(Context ctx, String token) {
        if (!token.equals(ctx.header("X-Admin-Token"))) {
            throw new ApiException(403, "forbidden", "This operation needs the X-Admin-Token header");
        }
    }

}
