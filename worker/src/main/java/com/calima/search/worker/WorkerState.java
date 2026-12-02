package com.calima.search.worker;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/** Identity, current roles and counters of one worker process. */
final class WorkerState {

    static final List<String> ALL_ROLES = List.of("ingest", "index", "search");

    /** What this worker has done: the evidence behind the node-by-task matrix. */
    static final class Counters {
        private final AtomicLong ingested = new AtomicLong();
        private final AtomicLong indexed = new AtomicLong();
        private final AtomicLong searches = new AtomicLong();
        private final AtomicLong ingestFailures = new AtomicLong();
        private final AtomicLong indexFailures = new AtomicLong();
        private final AtomicLong stale = new AtomicLong();
        private final AtomicLong copiesReceived = new AtomicLong();
        private final AtomicLong copiesServed = new AtomicLong();
        private final AtomicLong fetchedRemote = new AtomicLong();
        private volatile Map<String, Object> lastIngest;
        private volatile Map<String, Object> lastIndex;
        private volatile String lastSearchRequestId;
        private volatile long lastSearchAt;

        void ingested(int bookId, String token) {
            ingested.incrementAndGet();
            lastIngest = Map.of("book_id", bookId, "task_token", token, "at", System.currentTimeMillis());
        }

        void indexed(int bookId, String token, long version) {
            indexed.incrementAndGet();
            lastIndex = Map.of("book_id", bookId, "task_token", token, "version", version, "at", System.currentTimeMillis());
        }

        void searched(String requestId) {
            searches.incrementAndGet();
            if (requestId != null) {
                lastSearchRequestId = requestId;
            }
            lastSearchAt = System.currentTimeMillis();
        }

        void failed(String type) {
            (type.equals("ingest") ? ingestFailures : indexFailures).incrementAndGet();
        }

        void stale() {
            stale.incrementAndGet();
        }

        void copyReceived() {
            copiesReceived.incrementAndGet();
        }

        void copyServed() {
            copiesServed.incrementAndGet();
        }

        void fetchedRemote() {
            fetchedRemote.incrementAndGet();
        }

        Map<String, Object> describe() {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("ingested", ingested.get());
            d.put("indexed", indexed.get());
            d.put("searches_served", searches.get());
            d.put("ingest_failures", ingestFailures.get());
            d.put("index_failures", indexFailures.get());
            d.put("stale_completions", stale.get());
            d.put("document_copies_received", copiesReceived.get());
            d.put("document_copies_served", copiesServed.get());
            d.put("documents_fetched_from_peers", fetchedRemote.get());
            d.put("last_ingest", lastIngest);
            d.put("last_index", lastIndex);
            d.put("last_search_request_id", lastSearchRequestId);
            d.put("last_search_at", lastSearchAt);
            return d;
        }
    }

    private final String workerId;
    private final Counters counters = new Counters();
    private volatile Set<String> roles;
    private volatile boolean registered;

    WorkerState(String workerId, List<String> roles) {
        this.workerId = workerId;
        this.roles = validate(roles);
    }

    static Set<String> validate(List<String> roles) {
        for (String role : roles) {
            if (!ALL_ROLES.contains(role)) {
                throw new IllegalArgumentException("Unknown role " + role + "; roles are " + ALL_ROLES);
            }
        }
        return Set.copyOf(roles);
    }

    String workerId() {
        return workerId;
    }

    Counters counters() {
        return counters;
    }

    boolean hasRole(String role) {
        return roles.contains(role);
    }

    List<String> roles() {
        return ALL_ROLES.stream().filter(roles::contains).toList();
    }

    void setRoles(List<String> newRoles) {
        roles = validate(newRoles);
    }

    boolean registered() {
        return registered;
    }

    void markRegistered() {
        registered = true;
    }

    void registrationLost() {
        registered = false;
    }
}
