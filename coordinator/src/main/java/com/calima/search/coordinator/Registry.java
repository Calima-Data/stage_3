package com.calima.search.coordinator;

import com.calima.search.common.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service discovery and health checking, the role Consul plays in the example deployment.
 *
 * <p>Workers <b>register</b> when they start (and again every few seconds, so a restarted
 * coordinator relearns them). The coordinator then <b>checks</b> each one actively: every
 * {@code CHECK_INTERVAL_MS} it calls {@code GET /health} with a short deadline. The answer says
 * whether the process is alive and whether it is ready to serve searches for the required index
 * state, together with its resource use and counters.
 *
 * <ul>
 *   <li>A worker joins the search pool on the first check that reports it ready.</li>
 *   <li>It leaves the pool as soon as a check reports it not ready, or after {@code FAIL_THRESHOLD}
 *       consecutive failed checks (no answer within the deadline).</li>
 *   <li>After {@code DEAD_THRESHOLD} consecutive failures it is declared dead and its task claims
 *       are released, so that another worker takes the tasks over without waiting for leases.</li>
 * </ul>
 * Every change is recorded as an event with its timestamp, which is the evidence of discovery,
 * removal and recovery.
 */
public final class Registry {

    private static final Logger LOG = LoggerFactory.getLogger(Registry.class);

    /** What the coordinator knows about one worker. */
    public static final class Worker {
        final String id;
        volatile String url;
        volatile String host;
        volatile String hostname;
        volatile String hazelcast;
        volatile String design;
        volatile List<String> roles = List.of();
        volatile long registeredAt;
        volatile long lastSeenAt;
        volatile int consecutiveFailures;
        volatile boolean alive;
        volatile boolean searchReady;
        volatile boolean inPool;
        volatile JsonObject lastHealth;
        volatile JsonObject registration;

        Worker(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public String url() {
            return url;
        }

        public boolean alive() {
            return alive;
        }

        public boolean inPool() {
            return inPool;
        }

        Map<String, Object> describe() {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("worker_id", id);
            d.put("url", url);
            d.put("host", host);
            d.put("hostname", hostname);
            d.put("design", design);
            d.put("roles", roles);
            d.put("hazelcast", hazelcast);
            d.put("alive", alive);
            d.put("search_ready", searchReady);
            d.put("in_search_pool", inPool);
            d.put("consecutive_failures", consecutiveFailures);
            d.put("registered_at", registeredAt);
            d.put("last_seen_at", lastSeenAt);
            d.put("registration", registration);
            d.put("health", lastHealth);
            return d;
        }
    }

    /** Called when the health checks decide a worker is dead or alive again. */
    public interface Listener {
        void dead(Worker worker, long now);

        void event(long now, String kind, String workerId, String detail);
    }

    private final Map<String, Worker> workers = new ConcurrentHashMap<>();
    private final Http http = new Http(Duration.ofMillis(500));
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> daemon(r, "health-scheduler"));
    private final ExecutorService checkers = Executors.newFixedThreadPool(16, r -> daemon(r, "health-check"));
    private final AtomicInteger roundRobin = new AtomicInteger();
    private final Duration checkTimeout;
    private final long intervalMs;
    private final int failThreshold;
    private final int deadThreshold;
    private final Listener listener;
    private volatile long poolChangedAt;

    public Registry(long intervalMs, long checkTimeoutMs, int failThreshold, int deadThreshold, Listener listener) {
        this.intervalMs = intervalMs;
        this.checkTimeout = Duration.ofMillis(checkTimeoutMs);
        this.failThreshold = failThreshold;
        this.deadThreshold = deadThreshold;
        this.listener = listener;
    }

    private static Thread daemon(Runnable r, String name) {
        Thread thread = new Thread(r, name);
        thread.setDaemon(true);
        return thread;
    }

    public void start() {
        scheduler.scheduleWithFixedDelay(this::checkAll, 0, intervalMs, TimeUnit.MILLISECONDS);
    }

    public void stop() {
        scheduler.shutdownNow();
        checkers.shutdownNow();
    }

    /** Adds or refreshes a worker. A worker that registers again after being dead is checked anew. */
    public Worker register(JsonObject registration, long now) {
        String id = registration.get("worker_id").getAsString();
        Worker worker = workers.computeIfAbsent(id, Worker::new);
        boolean isNew = worker.registeredAt == 0;
        String url = registration.get("url").getAsString();
        boolean moved = worker.url != null && !worker.url.equals(url);
        worker.url = url;
        worker.host = text(registration, "host");
        worker.hostname = text(registration, "hostname");
        worker.hazelcast = text(registration, "hazelcast");
        worker.design = text(registration, "design");
        worker.registration = registration;
        if (registration.has("roles")) {
            List<String> roles = new ArrayList<>();
            registration.getAsJsonArray("roles").forEach(r -> roles.add(r.getAsString()));
            worker.roles = List.copyOf(roles);
        }
        if (isNew || moved) {
            worker.registeredAt = now;
            listener.event(now, "registered", id, "url " + url + ", roles " + worker.roles);
            LOG.info("Worker {} registered at {} with roles {}", id, url, worker.roles);
        }
        return worker;
    }

    public Worker get(String id) {
        return workers.get(id);
    }

    public List<Worker> all() {
        List<Worker> list = new ArrayList<>(workers.values());
        list.sort(Comparator.comparing(Worker::id));
        return list;
    }

    public List<Map<String, Object>> describeAll() {
        return all().stream().map(Worker::describe).toList();
    }

    /** The search backends to route to: alive, assigned the search role, and ready. */
    public List<Map<String, Object>> searchPool() {
        List<Map<String, Object>> pool = new ArrayList<>();
        for (Worker worker : all()) {
            if (worker.inPool) {
                pool.add(Map.of("worker_id", worker.id, "url", worker.url));
            }
        }
        return pool;
    }

    public long poolChangedAt() {
        return poolChangedAt;
    }

    /** Workers that can receive a document copy: alive, other than the one storing it, in turn. */
    public List<Worker> replicaTargets(String excluding, int count) {
        List<Worker> candidates = all().stream().filter(w -> w.alive && !w.id.equals(excluding)).toList();
        List<Worker> chosen = new ArrayList<>();
        if (candidates.isEmpty()) {
            return chosen;
        }
        int start = Math.floorMod(roundRobin.getAndIncrement(), candidates.size());
        for (int i = 0; i < Math.min(count, candidates.size()); i++) {
            chosen.add(candidates.get((start + i) % candidates.size()));
        }
        return chosen;
    }

    /** Hazelcast addresses of the workers of a design, so a new member knows whom to join. */
    public List<String> hazelcastMembers() {
        return all().stream().filter(w -> w.hazelcast != null && !w.hazelcast.isBlank()).map(w -> w.hazelcast).toList();
    }

    private void checkAll() {
        for (Worker worker : workers.values()) {
            checkers.submit(() -> check(worker));
        }
    }

    private void check(Worker worker) {
        long now = System.currentTimeMillis();
        JsonObject health = null;
        try {
            Http.Response response = http.get(worker.url + "/health", checkTimeout);
            if (response.status() == 200) {
                health = response.json();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception e) {
            // counted as a failed check below
        }
        synchronized (worker) {
            if (health != null) {
                onSuccess(worker, health, now);
            } else {
                onFailure(worker, now);
            }
        }
    }

    private void onSuccess(Worker worker, JsonObject health, long now) {
        worker.lastHealth = health;
        worker.lastSeenAt = now;
        worker.consecutiveFailures = 0;
        if (health.has("roles")) {
            List<String> roles = new ArrayList<>();
            health.getAsJsonArray("roles").forEach(r -> roles.add(r.getAsString()));
            worker.roles = List.copyOf(roles);
        }
        if (!worker.alive) {
            worker.alive = true;
            listener.event(now, "alive", worker.id, "health check passing");
        }
        JsonElement ready = health.get("search_ready");
        boolean searchReady = ready != null && ready.getAsBoolean() && worker.roles.contains("search");
        worker.searchReady = searchReady;
        setPool(worker, searchReady, now, searchReady ? "ready" : "not ready: " + text(health, "search_reason"));
    }

    private void onFailure(Worker worker, long now) {
        worker.consecutiveFailures++;
        if (worker.consecutiveFailures >= failThreshold) {
            worker.searchReady = false;
            setPool(worker, false, now, worker.consecutiveFailures + " failed checks");
        }
        if (worker.alive && worker.consecutiveFailures >= deadThreshold) {
            worker.alive = false;
            listener.event(now, "dead", worker.id, worker.consecutiveFailures + " failed checks");
            LOG.warn("Worker {} declared dead after {} failed checks", worker.id, worker.consecutiveFailures);
            listener.dead(worker, now);
        }
    }

    private void setPool(Worker worker, boolean inPool, long now, String reason) {
        if (worker.inPool != inPool) {
            worker.inPool = inPool;
            poolChangedAt = now;
            listener.event(now, inPool ? "pool_join" : "pool_leave", worker.id, reason);
            LOG.info("Search pool: {} {} ({})", inPool ? "added" : "removed", worker.id, reason);
        }
    }

    private static String text(JsonObject object, String name) {
        JsonElement value = object == null ? null : object.get(name);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
}
