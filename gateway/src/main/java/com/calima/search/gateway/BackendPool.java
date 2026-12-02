package com.calima.search.gateway;

import com.calima.search.common.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The set of search backends the gateway routes to, the role Consul Template plays for Nginx.
 *
 * <p>Two sources change it. The coordinator's registry, polled every {@code POOL_REFRESH_MS}, says
 * which workers passed their readiness checks: that is how new or recovered instances join and how
 * unready ones leave. In addition the gateway ejects a backend on its own as soon as a request to it
 * fails at the connection level, for {@code EJECT_MS}, so that a dead node stops receiving traffic
 * before the next health check notices. Every change is written to {@code pool-events.csv}.
 */
final class BackendPool {

    record Backend(String workerId, String url) {
    }

    private static final Logger LOG = LoggerFactory.getLogger(BackendPool.class);

    private final String coordinatorUrl;
    private final long ejectMs;
    private final Http http = new Http(Duration.ofMillis(500));
    private final AtomicInteger next = new AtomicInteger();
    private final Map<String, Long> ejectedUntil = new ConcurrentHashMap<>();
    private final List<Map<String, Object>> events = new CopyOnWriteArrayList<>();
    private final BufferedWriter eventLog;
    private volatile List<Backend> backends = List.of();
    private volatile boolean coordinatorReachable = true;
    private volatile long lastRefreshAt;

    BackendPool(String coordinatorUrl, long ejectMs, Path logDir) throws IOException {
        this.coordinatorUrl = coordinatorUrl;
        this.ejectMs = ejectMs;
        Files.createDirectories(logDir);
        Path file = logDir.resolve("pool-events.csv");
        boolean fresh = !Files.exists(file);
        this.eventLog = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        if (fresh) {
            eventLog.write("at_ms,event,worker_id,url,source\n");
            eventLog.flush();
        }
    }

    /** Fetches the ready backends from the registry and records who joined and who left. */
    void refresh() {
        long now = System.currentTimeMillis();
        try {
            Http.Response response = http.get(coordinatorUrl + "/registry/search", Duration.ofMillis(800));
            JsonObject body = response.json();
            if (response.status() != 200 || body == null) {
                throw new IOException("registry answered " + response.status());
            }
            List<Backend> fresh = new ArrayList<>();
            for (JsonElement element : body.getAsJsonArray("backends")) {
                JsonObject backend = element.getAsJsonObject();
                fresh.add(new Backend(backend.get("worker_id").getAsString(), backend.get("url").getAsString()));
            }
            List<Backend> previous = backends;
            for (Backend backend : fresh) {
                if (!previous.contains(backend)) {
                    record(now, "join", backend, "registry");
                }
            }
            for (Backend backend : previous) {
                if (!fresh.contains(backend)) {
                    record(now, "leave", backend, "registry");
                }
            }
            backends = List.copyOf(fresh);
            lastRefreshAt = now;
            if (!coordinatorReachable) {
                coordinatorReachable = true;
                record(now, "registry_reachable", null, "registry");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Keep routing with the last known pool: searches must not depend on the coordinator.
            if (coordinatorReachable) {
                coordinatorReachable = false;
                record(now, "registry_unreachable", null, "registry");
                LOG.warn("Coordinator unreachable, keeping the last pool of {} backends: {}", backends.size(), e.toString());
            }
        }
    }

    /** Backends in routing order for one request: round-robin over the ready, non-ejected ones. */
    List<Backend> route() {
        long now = System.currentTimeMillis();
        List<Backend> usable = new ArrayList<>();
        for (Backend backend : backends) {
            Long until = ejectedUntil.get(backend.workerId());
            if (until == null || until <= now) {
                usable.add(backend);
            }
        }
        if (usable.isEmpty()) {
            return usable;
        }
        int start = Math.floorMod(next.getAndIncrement(), usable.size());
        List<Backend> ordered = new ArrayList<>(usable.size());
        for (int i = 0; i < usable.size(); i++) {
            ordered.add(usable.get((start + i) % usable.size()));
        }
        return ordered;
    }

    /** Stops sending traffic to a backend that just failed, until the ejection expires. */
    void eject(Backend backend, String reason) {
        long now = System.currentTimeMillis();
        Long previous = ejectedUntil.put(backend.workerId(), now + ejectMs);
        if (previous == null || previous <= now) {
            record(now, "eject", backend, "gateway: " + reason);
        }
    }

    List<Backend> backends() {
        return backends;
    }

    Map<String, Object> describe() {
        long now = System.currentTimeMillis();
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("now_ms", now);
        d.put("last_refresh_at", lastRefreshAt);
        d.put("coordinator_reachable", coordinatorReachable);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Backend backend : backends) {
            Long until = ejectedUntil.get(backend.workerId());
            list.add(Map.of("worker_id", backend.workerId(), "url", backend.url(), "ejected", until != null && until > now));
        }
        d.put("backends", list);
        return d;
    }

    List<Map<String, Object>> events(long since) {
        return events.stream().filter(e -> (long) e.get("at_ms") > since).toList();
    }

    private synchronized void record(long now, String event, Backend backend, String source) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("at_ms", now);
        e.put("event", event);
        e.put("worker_id", backend == null ? null : backend.workerId());
        e.put("url", backend == null ? null : backend.url());
        e.put("source", source);
        events.add(e);
        try {
            eventLog.write(now + "," + event + "," + (backend == null ? "" : backend.workerId()) + ","
                    + (backend == null ? "" : backend.url()) + "," + source.replace(',', ';') + "\n");
            eventLog.flush();
        } catch (IOException ex) {
            LOG.warn("Could not write the pool event log: {}", ex.toString());
        }
        LOG.info("Pool {} {} ({})", event, backend == null ? "" : backend.workerId(), source);
    }
}
