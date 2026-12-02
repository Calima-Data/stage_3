package com.calima.search.gateway;

import com.calima.search.common.ApiException;
import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.calima.search.common.HttpServers;
import com.calima.search.common.Json;
import com.calima.search.common.SystemMetrics;
import io.javalin.Javalin;
import io.javalin.http.Context;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The gateway: the single public entry point of the search API (supporting infrastructure, not an
 * application worker).
 *
 * <p><b>Public routes</b> (port {@code PORT}, 8080 by default), and the internal route each maps to on
 * a search worker:
 * <pre>
 *   GET /search?q=...&amp;...        -&gt; GET {worker}/search?q=...&amp;...      (unchanged)
 *   GET /search/filters             -&gt; GET {worker}/search/filters          (unchanged)
 *   GET /books/{id}                 -&gt; GET {worker}/books/{id}              (unchanged)
 *   GET /documents/{w1+w2+...}      -&gt; GET {worker}/search?q=w1 w2&amp;limit=10 (path translated)
 * </pre>
 * {@code /documents/...} is the route of the course's load-testing client. Health checks, task
 * operations and the routing table are not public: they live on the coordinator and on the
 * gateway's separate admin port ({@code ADMIN_PORT}, 8081).
 *
 * <p>Each request gets an {@code X-Request-Id} (the caller's, or a new one), is forwarded to the
 * next ready backend in turn, and answers with {@code X-Backend} naming the worker that served it.
 * A connection failure, timeout or 503 ejects that backend and the request is retried on the next
 * one, up to {@code MAX_ATTEMPTS} backends (3): searches are read-only, so a retry cannot duplicate
 * any effect. Three attempts let a request survive two dead backends that the routing table has not
 * dropped yet, which is the situation right after two machines fail together.
 */
public final class GatewayApp {

    private static final Logger LOG = LoggerFactory.getLogger(GatewayApp.class);
    private static final List<String> PASSED_HEADERS = List.of("X-Index-Version", "X-Worker-Id", "Retry-After");

    /** The running gateway, so that tests can stop it. */
    public record Running(Javalin publicServer, Javalin adminServer, ScheduledExecutorService refresher) {
        public void stop() {
            refresher.shutdownNow();
            publicServer.stop();
            adminServer.stop();
        }
    }

    private GatewayApp() {
    }

    public static void main(String[] args) throws IOException {
        Config config = Config.load(args);
        Running running = create(config);
        running.publicServer().start(config.getInt("PORT", 8080));
        running.adminServer().start(config.getInt("ADMIN_PORT", 8081));
        LOG.info("Gateway on port {} (admin {}), coordinator {}", config.getInt("PORT", 8080),
                config.getInt("ADMIN_PORT", 8081), config.get("COORDINATOR_URL", "http://localhost:7000"));
    }

    public static Running create(Config config) throws IOException {
        SystemMetrics.start();
        String coordinator = config.get("COORDINATOR_URL", "http://localhost:7000");
        Path logDir = Path.of(config.get("DATA_DIR", "data/gateway"));
        BackendPool pool = new BackendPool(coordinator, config.getInt("EJECT_MS", 3000), logDir);
        Duration backendTimeout = Duration.ofMillis(config.getInt("BACKEND_TIMEOUT_MS", 5000));
        int maxAttempts = Math.max(1, config.getInt("MAX_ATTEMPTS", 3));
        Http http = new Http(Duration.ofMillis(config.getInt("BACKEND_CONNECT_TIMEOUT_MS", 500)));
        AccessLog accessLog = new AccessLog(logDir.resolve("access.csv"));
        Map<String, AtomicLong> servedBy = new ConcurrentHashMap<>();
        AtomicLong requests = new AtomicLong();
        AtomicLong failures = new AtomicLong();
        AtomicLong retries = new AtomicLong();
        String gatewayId = config.get("GATEWAY_ID", "gw-" + Long.toHexString(ThreadLocalRandom.current().nextLong() & 0xffffff));
        AtomicLong sequence = new AtomicLong();

        ScheduledExecutorService refresher = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "pool-refresh");
            thread.setDaemon(true);
            return thread;
        });
        refresher.scheduleWithFixedDelay(pool::refresh, 0, config.getInt("POOL_REFRESH_MS", 500), TimeUnit.MILLISECONDS);

        Proxy proxy = (ctx, internalPath) -> {
            long start = System.nanoTime();
            requests.incrementAndGet();
            String requestId = ctx.header("X-Request-Id");
            if (requestId == null || requestId.isBlank() || requestId.length() > 100) {
                requestId = gatewayId + "-" + sequence.incrementAndGet();
            }
            ctx.header("X-Request-Id", requestId);
            List<BackendPool.Backend> route = pool.route();
            String lastError = "no ready search backend";
            int attempts = 0;
            for (BackendPool.Backend backend : route) {
                if (attempts == maxAttempts) {
                    break;
                }
                attempts++;
                try {
                    Http.Response response = http.get(backend.url() + internalPath, backendTimeout, "X-Request-Id", requestId);
                    if (response.status() == 503) {
                        pool.eject(backend, "answered 503");
                        lastError = backend.workerId() + " answered 503";
                        continue;
                    }
                    for (String name : PASSED_HEADERS) {
                        String value = response.header(name);
                        if (value != null) {
                            ctx.header(name, value);
                        }
                    }
                    ctx.header("X-Backend", backend.workerId());
                    ctx.header("X-Gateway-Attempts", String.valueOf(attempts));
                    ctx.status(response.status()).contentType("application/json").result(response.body());
                    servedBy.computeIfAbsent(backend.workerId(), id -> new AtomicLong()).incrementAndGet();
                    if (attempts > 1) {
                        retries.incrementAndGet();
                    }
                    accessLog.write(requestId, ctx.path(), backend.workerId(), response.status(), start, attempts);
                    return;
                } catch (IOException e) {
                    pool.eject(backend, e.getClass().getSimpleName());
                    lastError = backend.workerId() + ": " + e.getMessage();
                }
            }
            failures.incrementAndGet();
            accessLog.write(requestId, ctx.path(), "", 503, start, attempts);
            ctx.header("Retry-After", "1");
            Json.respond(ctx, 503, Map.of("error", "no_backend_available", "message", lastError));
        };

        Javalin publicApi = HttpServers.create(config, "gateway", () -> Map.of("gateway_id", gatewayId));
        publicApi.get("/search", ctx -> proxy.forward(ctx, "/search" + query(ctx)));
        publicApi.get("/search/filters", ctx -> proxy.forward(ctx, "/search/filters"));
        publicApi.get("/books/{book_id}", ctx -> {
            HttpServers.bookId(ctx.pathParam("book_id"));
            proxy.forward(ctx, "/books/" + ctx.pathParam("book_id"));
        });
        publicApi.get("/documents/{terms}", ctx -> {
            String words = String.join(" ", ctx.pathParam("terms").split("[+\\s]+")).trim();
            if (words.isEmpty()) {
                throw new ApiException(400, "missing_query", "Give at least one word: /documents/word1+word2");
            }
            proxy.forward(ctx, "/search?limit=10&q=" + URLEncoder.encode(words, StandardCharsets.UTF_8));
        });

        Javalin admin = HttpServers.create(config, "gateway-admin", () -> Map.of("gateway_id", gatewayId));
        admin.get("/admin/pool", ctx -> Json.respond(ctx, 200, pool.describe()));
        admin.get("/admin/pool-events", ctx -> {
            long since = Long.parseLong(ctx.queryParamAsClass("since", String.class).getOrDefault("0"));
            Json.respond(ctx, 200, Map.of("events", pool.events(since)));
        });
        admin.get("/admin/stats", ctx -> {
            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("now_ms", System.currentTimeMillis());
            stats.put("requests", requests.get());
            stats.put("failed_no_backend", failures.get());
            stats.put("served_after_retry", retries.get());
            Map<String, Long> by = new LinkedHashMap<>();
            servedBy.forEach((id, n) -> by.put(id, n.get()));
            stats.put("served_by", by);
            stats.put("metrics", SystemMetrics.snapshot());
            Json.respond(ctx, 200, stats);
        });
        publicApi.events(e -> e.serverStopped(accessLog::close));
        return new Running(publicApi, admin, refresher);
    }

    @FunctionalInterface
    private interface Proxy {
        void forward(Context ctx, String internalPath) throws Exception;
    }

    private static String query(Context ctx) {
        String query = ctx.queryString();
        return query == null || query.isEmpty() ? "" : "?" + query;
    }

    /** One CSV line per public request: who served it, how, and how long it took. */
    private static final class AccessLog {
        private final BufferedWriter writer;
        private long lastFlush;

        AccessLog(Path file) throws IOException {
            boolean fresh = !Files.exists(file);
            writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            if (fresh) {
                writer.write("at_ms,request_id,path,backend,status,latency_ms,attempts\n");
            }
        }

        synchronized void write(String requestId, String path, String backend, int status, long startNanos, int attempts) {
            long now = System.currentTimeMillis();
            try {
                writer.write(now + "," + requestId + "," + path.replace(',', ' ') + "," + backend + "," + status + ","
                        + String.format(java.util.Locale.ROOT, "%.2f", (System.nanoTime() - startNanos) / 1e6) + "," + attempts + "\n");
                if (now - lastFlush > 1000) {
                    writer.flush();
                    lastFlush = now;
                }
            } catch (IOException e) {
                // The access log is evidence, not part of serving: a full disk must not fail requests.
            }
        }

        synchronized void close() {
            try {
                writer.close();
            } catch (IOException ignored) {
                // closing on shutdown
            }
        }
    }
}
