package com.calima.search.worker;

import com.calima.search.common.Http;
import com.calima.search.common.Json;
import com.calima.search.core.BookIndex;
import com.calima.search.core.GutenbergParser;
import com.calima.search.core.Hashes;
import com.calima.search.core.MetadataExtractor;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The worker's ingestion and indexing threads. Each one pulls tasks of its type from the
 * coordinator while this worker holds that role, and reports every outcome with the claim's token.
 *
 * <p><b>Ingestion</b>: download from the source, split header and body, store locally, copy to the
 * peers the coordinator chose, and only then report the holders. The task becomes INGESTED, which
 * is what makes it visible to indexers, after every copy is complete.
 *
 * <p><b>Indexing</b>: read the document locally or from a holder (any node, over HTTP, checking its
 * checksum), build the book's index update, and publish it through the design's {@link IndexBackend}.
 */
final class Pipeline {

    private static final Logger LOG = LoggerFactory.getLogger(Pipeline.class);

    private final WorkerState state;
    private final CoordinatorClient coordinator;
    private final DocumentStore store;
    private final IndexBackend backend;
    private final MetadataExtractor extractor;
    private final Http http = new Http(Duration.ofSeconds(3));
    private final String sourceTemplate;
    private final Duration downloadTimeout;
    private final Duration peerTimeout = Duration.ofSeconds(30);
    private final long pollMs;
    private final List<Thread> threads = new ArrayList<>();
    private volatile boolean running;

    Pipeline(WorkerState state, CoordinatorClient coordinator, DocumentStore store, IndexBackend backend,
             MetadataExtractor extractor, String sourceTemplate, Duration downloadTimeout, long pollMs) {
        this.state = state;
        this.coordinator = coordinator;
        this.store = store;
        this.backend = backend;
        this.extractor = extractor;
        this.sourceTemplate = sourceTemplate;
        this.downloadTimeout = downloadTimeout;
        this.pollMs = pollMs;
    }

    void start(int ingestThreads, int indexThreads) {
        running = true;
        for (int i = 0; i < ingestThreads; i++) {
            spawn("ingest", i);
        }
        for (int i = 0; i < indexThreads; i++) {
            spawn("index", i);
        }
    }

    void stop() {
        running = false;
        threads.forEach(Thread::interrupt);
    }

    private void spawn(String type, int i) {
        Thread thread = new Thread(() -> loop(type), type + "-" + i);
        thread.setDaemon(true);
        thread.start();
        threads.add(thread);
    }

    private void loop(String type) {
        while (running) {
            try {
                if (!state.hasRole(type) || !state.registered()) {
                    Thread.sleep(pollMs);
                    continue;
                }
                CoordinatorClient.Claim claim = coordinator.claim(type);
                if (claim == null) {
                    Thread.sleep(pollMs);
                } else if (type.equals("ingest")) {
                    ingest(claim);
                } else {
                    index(claim);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (CoordinatorClient.UnknownWorkerException e) {
                state.registrationLost();
                sleepQuietly(pollMs);
            } catch (Exception e) {
                LOG.warn("{} loop: {}", type, e.toString());
                sleepQuietly(Math.max(pollMs, 1000));
            }
        }
    }

    private void ingest(CoordinatorClient.Claim claim) throws IOException, InterruptedException {
        int bookId = claim.bookId();
        GutenbergParser.Book book;
        try {
            Http.Response response = http.get(sourceTemplate.replace("{id}", Integer.toString(bookId)), downloadTimeout,
                    "User-Agent", "calima-search-engine/3.0");
            if (response.status() == 404) {
                fail(claim, "book_not_found", false, "ingest");
                return;
            }
            if (response.status() != 200) {
                fail(claim, "source answered " + response.status(), true, "ingest");
                return;
            }
            book = GutenbergParser.split(response.text());
        } catch (GutenbergParser.InvalidBookException e) {
            fail(claim, "invalid_book_format: " + e.getMessage(), false, "ingest");
            return;
        } catch (IOException e) {
            fail(claim, "download failed: " + e.getMessage(), true, "ingest");
            return;
        }
        byte[] body = book.body().getBytes(StandardCharsets.UTF_8);
        String sha = store.write(bookId, book.header(), body);
        List<String> holders = new ArrayList<>();
        holders.add(state.workerId());
        String copy = Json.GSON.toJson(Map.of("book_id", bookId, "sha256", sha, "header", book.header(), "body", book.body()));
        for (CoordinatorClient.Peer target : claim.replicaTargets()) {
            try {
                Http.Response response = http.put(target.url() + "/internal/docs/" + bookId + "?sha=" + sha,
                        copy.getBytes(StandardCharsets.UTF_8), peerTimeout, "Content-Type", "application/json");
                if (response.status() == 200) {
                    holders.add(target.workerId());
                } else {
                    LOG.warn("Book {}: copy to {} refused with {}", bookId, target.workerId(), response.status());
                }
            } catch (IOException e) {
                LOG.warn("Book {}: copy to {} failed: {}", bookId, target.workerId(), e.toString());
            }
        }
        try {
            coordinator.ingested(claim, sha, book.header().getBytes(StandardCharsets.UTF_8).length, body.length, holders);
            state.counters().ingested(bookId, claim.token());
        } catch (CoordinatorClient.StaleClaimException e) {
            state.counters().stale();
            LOG.info("Book {}: ingestion finished after the claim moved on; the files stay as an unused copy", bookId);
        }
    }

    private void index(CoordinatorClient.Claim claim) throws Exception {
        int bookId = claim.bookId();
        DocumentStore.Document document = null;
        List<String> tried = new ArrayList<>();
        if (store.has(bookId, claim.sha256())) {
            document = store.read(bookId, claim.sha256());
        }
        for (CoordinatorClient.Peer holder : claim.holders()) {
            if (document != null) {
                break;
            }
            if (holder.workerId().equals(state.workerId()) || holder.url() == null) {
                continue;
            }
            tried.add(holder.workerId());
            document = fetch(holder, bookId, claim.sha256());
        }
        if (document == null) {
            fail(claim, "document temporarily inaccessible: no holder answered among " + tried, true, "index");
            return;
        }
        BookIndex index = BookIndex.build(bookId, document.header(), document.body(), extractor, state.workerId(),
                System.currentTimeMillis());
        try {
            IndexBackend.Published published = backend.publish(index, claim);
            state.counters().indexed(bookId, claim.token(), published.version());
        } catch (CoordinatorClient.StaleClaimException e) {
            state.counters().stale();
            LOG.info("Book {}: index update refused, the claim moved on to another worker", bookId);
        }
    }

    private DocumentStore.Document fetch(CoordinatorClient.Peer holder, int bookId, String sha) {
        try {
            Http.Response response = http.get(holder.url() + "/internal/docs/" + bookId + "?sha=" + sha, peerTimeout);
            if (response.status() != 200) {
                return null;
            }
            JsonObject doc = response.json();
            byte[] body = doc.get("body").getAsString().getBytes(StandardCharsets.UTF_8);
            if (!Hashes.sha256(body).equals(sha)) {
                LOG.warn("Book {} from {} does not match its checksum", bookId, holder.workerId());
                return null;
            }
            state.counters().fetchedRemote();
            return new DocumentStore.Document(bookId, sha, doc.get("header").getAsString(), body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            LOG.info("Book {}: holder {} unreachable: {}", bookId, holder.workerId(), e.toString());
            return null;
        }
    }

    private void fail(CoordinatorClient.Claim claim, String error, boolean retryable, String type)
            throws IOException, InterruptedException {
        state.counters().failed(type);
        coordinator.failed(claim, error, retryable);
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
