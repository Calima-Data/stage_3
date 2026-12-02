package com.calima.search.worker;

import com.calima.search.common.ApiException;
import com.calima.search.common.Config;
import com.calima.search.common.Hosts;
import com.calima.search.common.HttpServers;
import com.calima.search.common.Json;
import com.calima.search.common.SystemMetrics;
import com.calima.search.core.Answer;
import com.calima.search.core.MetadataExtractor;
import com.calima.search.core.SearchRequest;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.javalin.Javalin;
import io.javalin.http.Context;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * An application worker. Every worker runs the same software and can ingest, index and search;
 * {@code ROLES} chooses what it does at start, and the coordinator can change it at run time
 * through {@code PUT /internal/admin/roles}, with no restart and no code change.
 *
 * <p>HTTP endpoints, all on {@code PORT} (7100 by default):
 * <pre>
 *   GET  /search, /search/filters, /books/{id}   search API, called only by the gateway
 *   GET  /health                                  liveness, readiness, resources, counters (coordinator)
 *   GET  /internal/docs/{id}?sha=                 a stored document, for indexers on other nodes
 *   PUT  /internal/docs/{id}?sha=                 store a copy sent by the ingesting worker
 *   GET  /internal/docs                           every document stored here (integrity checks)
 *   PUT  /internal/admin/roles                    assign roles                      (X-Admin-Token)
 *   POST /internal/admin/halt?down_ms=            controlled process stop           (X-Admin-Token)
 *   POST /internal/admin/reset?scope=             clear local data between runs     (X-Admin-Token)
 *   GET  /internal/hz/placement, /internal/hz/locate?term=   design B partition placement
 * </pre>
 */
public final class WorkerApp {

    private static final Logger LOG = LoggerFactory.getLogger(WorkerApp.class);

    /** Exit status asking the supervisor to restart the worker after the requested downtime. */
    static final int HALT_EXIT_CODE = 75;

    /** The running worker, so that tests can stop it. */
    public record Running(Javalin server, IndexBackend backend, Pipeline pipeline, ScheduledExecutorService background) {
        public void stop() {
            pipeline.stop();
            background.shutdownNow();
            server.stop();
            backend.close();
        }
    }

    private WorkerApp() {
    }

    public static Running start(Config config) throws Exception {
        SystemMetrics.start();
        int port = config.getInt("PORT", 7100);
        // INFRA_HOST names the machine that runs the coordinator and the Gutenberg stand-in, so that a
        // lab machine needs that one value; explicit URLs still take precedence.
        String infra = config.get("INFRA_HOST", "localhost");
        String coordinatorUrl = config.get("COORDINATOR_URL", "http://" + infra + ":7000");
        String source = config.get("SOURCE", "gutenberg").equals("mock")
                ? "http://" + infra + ":7900/{id}" : "https://gutenberg.pglaf.org/cache/epub/{id}/pg{id}.txt";
        String host = config.get("ADVERTISE_HOST", Hosts.advertisedAddress(coordinatorUrl));
        String hostname = Hosts.hostname();
        String workerId = config.get("WORKER_ID", hostname + "-" + port);
        String design = config.get("DESIGN", "A").toUpperCase();
        String url = "http://" + host + ":" + port;
        Path dataDir = Path.of(config.get("DATA_DIR", "data/worker-" + port));
        Files.createDirectories(dataDir);
        String adminToken = config.get("ADMIN_TOKEN", "calima-lab");
        int ingestThreads = config.getInt("INGEST_THREADS", 2);
        int indexThreads = config.getInt("INDEX_THREADS", 2);
        int httpThreads = HttpServers.httpThreads(config);

        WorkerState state = new WorkerState(workerId, config.getList("ROLES", "ingest,index,search"));
        CoordinatorClient coordinator = new CoordinatorClient(coordinatorUrl, workerId, Duration.ofSeconds(10));
        DocumentStore store = new DocumentStore(dataDir.resolve("datalake"));
        IndexBackend backend = switch (design) {
            case "A" -> new LocalReplica(dataDir, coordinator, workerId, config.getInt("SEARCH_CACHE_SIZE", 1000),
                    config.getInt("READY_MAX_AGE_MS", 5000), config.getInt("LOG_POLL_MS", 200), config.getInt("SQLITE_POOL_SIZE", 16));
            case "B" -> new HazelcastIndex(config, coordinator, host);
            default -> throw new IllegalArgumentException("DESIGN must be A or B, got " + design);
        };
        backend.searchRoleChanged(state.hasRole("search"));
        Pipeline pipeline = new Pipeline(state, coordinator, store, backend,
                new MetadataExtractor(MetadataExtractor.loadYearOverrides(config.get("YEAR_OVERRIDES_PATH", null))),
                config.get("GUTENBERG_URL_TEMPLATE", source),
                Duration.ofMillis(config.getInt("DOWNLOAD_TIMEOUT_MS", 30_000)), config.getInt("POLL_MS", 200));

        Map<String, Object> threads = new LinkedHashMap<>();
        threads.put("http", httpThreads);
        threads.put("ingest", ingestThreads);
        threads.put("index", indexThreads);
        Map<String, Object> registration = new LinkedHashMap<>();
        registration.put("worker_id", workerId);
        registration.put("url", url);
        registration.put("host", host);
        registration.put("hostname", hostname);
        registration.put("design", design);
        registration.put("pid", ProcessHandle.current().pid());
        registration.put("threads", threads);
        registration.put("cores", Runtime.getRuntime().availableProcessors());
        registration.put("max_heap_mb", Runtime.getRuntime().maxMemory() / (1024 * 1024));
        registration.put("data_dir", dataDir.toAbsolutePath().toString());
        if (backend instanceof HazelcastIndex hz) {
            registration.put("hazelcast", hz.memberAddress());
        }

        // Readiness, the index description and the disk scan are computed in the background: /health
        // answers from memory, never waits on the network or the disk, and so cannot be slowed down by
        // a busy index into looking like a dead node.
        Map<String, Object> cached = new java.util.concurrent.ConcurrentHashMap<>();
        cached.put("ready", false);
        cached.put("reason", "starting");
        cached.put("version", 0L);
        cached.put("index", Map.of());
        cached.put("docs", 0);
        cached.put("docs_bytes", 0L);
        ScheduledExecutorService background = Executors.newScheduledThreadPool(3, r -> {
            Thread thread = new Thread(r, "worker-background");
            thread.setDaemon(true);
            return thread;
        });
        background.scheduleWithFixedDelay(() -> {
            try {
                String reason = state.registered() ? backend.notReadyReason() : "not registered with the coordinator";
                cached.put("ready", reason == null);
                cached.put("reason", reason == null ? "ready" : reason);
                cached.put("version", backend.version());
            } catch (RuntimeException e) {
                cached.put("ready", false);
                cached.put("reason", "readiness probe failed: " + e);
            }
        }, 0, 300, TimeUnit.MILLISECONDS);
        background.scheduleWithFixedDelay(() -> {
            try {
                cached.put("index", backend.describe());
            } catch (RuntimeException e) {
                // reported as the previous value
            }
        }, 0, 2, TimeUnit.SECONDS);
        background.scheduleWithFixedDelay(() -> {
            try {
                cached.put("docs", store.list().size());
                cached.put("docs_bytes", store.bytes());
            } catch (Exception e) {
                // reported as the previous values
            }
        }, 0, 5, TimeUnit.SECONDS);

        Javalin app = HttpServers.create(config, "worker", () -> Map.of("worker_id", workerId, "design", design));
        app.before(ctx -> ctx.header("X-Worker-Id", workerId));

        app.get("/health", ctx -> {
            Map<String, Object> health = new LinkedHashMap<>();
            health.put("worker_id", workerId);
            health.put("url", url);
            health.put("host", host);
            health.put("hostname", hostname);
            health.put("design", design);
            health.put("live", true);
            health.put("roles", state.roles());
            health.put("search_ready", cached.get("ready"));
            health.put("search_reason", cached.get("reason"));
            health.put("index_version", cached.get("version"));
            health.put("pid", ProcessHandle.current().pid());
            health.put("uptime_ms", ManagementFactory.getRuntimeMXBean().getUptime());
            health.put("threads", threads);
            health.put("counters", state.counters().describe());
            health.put("documents", Map.of("stored", cached.get("docs"), "bytes", cached.get("docs_bytes")));
            health.put("index", cached.get("index"));
            health.put("metrics", SystemMetrics.snapshot());
            health.put("now_ms", System.currentTimeMillis());
            try {
                Json.respond(ctx, 200, health);
            } catch (RuntimeException e) {
                // The process is alive even if a detail cannot be written: answer with the essentials.
                Map<String, Object> essential = new LinkedHashMap<>();
                for (String key : List.of("worker_id", "url", "host", "hostname", "design", "live", "roles", "search_ready",
                        "search_reason", "index_version", "pid", "threads", "now_ms")) {
                    essential.put(key, health.get(key));
                }
                essential.put("health_detail_error", e.toString());
                Json.respond(ctx, 200, essential);
            }
        });

        // ---------------------------------------------------------------- search API (behind the gateway)
        app.get("/search", ctx -> {
            requireReady(cached, state);
            SearchRequest request = SearchRequest.parse(ctx.queryParamMap());
            Answer answer = backend.search().search(request);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("query", request.query());
            body.put("filters", request.filters());
            body.put("total", answer.total());
            body.put("offset", request.offset());
            body.put("limit", request.limit());
            body.put("results", answer.results());
            ctx.header("X-Index-Version", Long.toString(answer.version()));
            state.counters().searched(ctx.header("X-Request-Id"));
            Json.respond(ctx, 200, body);
        });
        app.get("/search/filters", ctx -> {
            requireReady(cached, state);
            state.counters().searched(ctx.header("X-Request-Id"));
            Json.respond(ctx, 200, backend.search().filters());
        });
        app.get("/books/{book_id}", ctx -> {
            requireReady(cached, state);
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            Map<String, Object> book = backend.search().book(bookId);
            state.counters().searched(ctx.header("X-Request-Id"));
            if (book == null) {
                throw new ApiException(404, "book_not_found", "Book " + bookId + " is not published");
            }
            Json.respond(ctx, 200, book);
        });

        // ---------------------------------------------------------------- datalake between nodes
        app.get("/internal/docs/{book_id}", ctx -> {
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            String sha = ctx.queryParam("sha");
            DocumentStore.Document document = sha == null ? null : store.read(bookId, sha);
            if (document == null) {
                throw new ApiException(404, "document_not_here", "Book " + bookId + " with that checksum is not stored here");
            }
            state.counters().copyServed();
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("book_id", bookId);
            body.put("sha256", sha);
            body.put("header", document.header());
            body.put("body", new String(document.body(), StandardCharsets.UTF_8));
            Json.respond(ctx, 200, body);
        });
        app.put("/internal/docs/{book_id}", ctx -> {
            int bookId = HttpServers.bookId(ctx.pathParam("book_id"));
            JsonObject doc = JsonParser.parseString(ctx.body()).getAsJsonObject();
            String expected = ctx.queryParam("sha");
            byte[] body = doc.get("body").getAsString().getBytes(StandardCharsets.UTF_8);
            String sha = com.calima.search.core.Hashes.sha256(body);
            if (expected == null || !expected.equals(sha)) {
                throw new ApiException(400, "checksum_mismatch", "The copy of book " + bookId + " does not match " + expected);
            }
            store.write(bookId, doc.get("header").getAsString(), body);
            state.counters().copyReceived();
            Json.respond(ctx, 200, Map.of("book_id", bookId, "sha256", sha, "stored_by", workerId));
        });
        app.get("/internal/docs", ctx -> {
            List<Map<String, Object>> docs = new ArrayList<>();
            for (DocumentStore.Stored stored : store.list()) {
                docs.add(Map.of("book_id", stored.bookId(), "sha256", stored.sha256(), "bytes", stored.bytes()));
            }
            Json.respond(ctx, 200, Map.of("worker_id", workerId, "documents", docs));
        });

        // ---------------------------------------------------------------- operations
        app.put("/internal/admin/roles", ctx -> {
            requireAdmin(ctx, adminToken);
            JsonObject body = JsonParser.parseString(ctx.body()).getAsJsonObject();
            List<String> roles = new ArrayList<>();
            for (JsonElement role : body.getAsJsonArray("roles")) {
                roles.add(role.getAsString());
            }
            try {
                state.setRoles(roles);
            } catch (IllegalArgumentException e) {
                throw new ApiException(400, "invalid_roles", e.getMessage());
            }
            backend.searchRoleChanged(state.hasRole("search"));
            LOG.info("Roles changed to {}", state.roles());
            Json.respond(ctx, 200, Map.of("worker_id", workerId, "roles", state.roles()));
        });
        app.post("/internal/admin/halt", ctx -> {
            requireAdmin(ctx, adminToken);
            long downMs = Long.parseLong(ctx.queryParamAsClass("down_ms", String.class).getOrDefault("0"));
            long restartAt = System.currentTimeMillis() + downMs;
            String marker = System.getenv("SUPERVISOR_MARKER");
            if (marker != null) {
                Files.writeString(Path.of(marker), Long.toString(restartAt));
            }
            LOG.warn("Controlled process stop requested; restart planned at {}", restartAt);
            Json.respond(ctx, 202, Map.of("worker_id", workerId, "halting", true, "restart_at_ms", restartAt,
                    "supervised", marker != null));
            Thread killer = new Thread(() -> {
                try {
                    Thread.sleep(150);
                } catch (InterruptedException ignored) {
                    // halting anyway
                }
                Runtime.getRuntime().halt(HALT_EXIT_CODE);
            });
            killer.setDaemon(false);
            killer.start();
        });
        app.post("/internal/admin/reset", ctx -> {
            requireAdmin(ctx, adminToken);
            boolean cluster = "cluster".equals(ctx.queryParam("scope"));
            store.clear();
            backend.reset(cluster);
            Json.respond(ctx, 200, Map.of("worker_id", workerId, "reset", cluster ? "local data and shared index" : "local data"));
        });
        if (backend instanceof HazelcastIndex hz) {
            app.get("/internal/hz/placement", ctx -> Json.respond(ctx, 200, hz.placement()));
            app.get("/internal/hz/locate", ctx -> {
                String term = ctx.queryParam("term");
                if (term == null || term.isBlank()) {
                    throw new ApiException(400, "missing_term", "term is required");
                }
                Json.respond(ctx, 200, hz.locate(com.calima.search.common.Tokenizer.normalize(term)));
            });
        }

        app.start(port);
        LOG.info("Worker {} (design {}) at {} with roles {}", workerId, design, url, state.roles());

        // Register now and every few seconds, so a restarted coordinator relearns this worker.
        long registerEveryMs = config.getInt("REGISTER_EVERY_MS", 5000);
        Thread registrar = new Thread(() -> {
            boolean backendStarted = false;
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    registration.put("roles", state.roles());
                    coordinator.register(registration);
                    if (!backendStarted) {
                        // Design B joins the Hazelcast cluster here, with the members the registry knows.
                        backend.start(registration);
                        backendStarted = true;
                    }
                    if (!state.registered()) {
                        LOG.info("Registered with the coordinator at {}", coordinatorUrl);
                    }
                    // Only now may the pipeline claim work: the index backend is ready to publish.
                    state.markRegistered();
                    Thread.sleep(registerEveryMs);
                } catch (InterruptedException e) {
                    return;
                } catch (Exception e) {
                    LOG.warn("Registration with {} failed: {}", coordinatorUrl, e.toString());
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException interrupted) {
                        return;
                    }
                }
            }
        }, "registrar");
        registrar.setDaemon(true);
        registrar.start();
        pipeline.start(ingestThreads, indexThreads);
        return new Running(app, backend, pipeline, background);
    }

    private static void requireReady(Map<String, Object> cached, WorkerState state) {
        if (!state.hasRole("search") || !Boolean.TRUE.equals(cached.get("ready"))) {
            throw new ApiException(503, "not_ready", "This worker cannot serve searches now: " + cached.get("reason"), 1);
        }
    }

    private static void requireAdmin(Context ctx, String token) {
        if (!token.equals(ctx.header("X-Admin-Token"))) {
            throw new ApiException(403, "forbidden", "This operation needs the X-Admin-Token header");
        }
    }
}
