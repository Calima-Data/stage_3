package com.calima.search.tools;

import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Data integrity, checked separately from availability.
 *
 * <p><b>Documents.</b> For every document the coordinator acknowledged (task INGESTED or INDEXED),
 * count the nodes that hold it with the acknowledged checksum. Zero reachable copies is
 * <i>temporarily inaccessible</i> if a holder is down, and <i>lost</i> otherwise.
 *
 * <p><b>Index.</b> For every acknowledged update (task INDEXED), ask every ready search backend for
 * the book: it must be there with the word count the indexer reported. A missing book is lost or
 * stale data; a different word count means duplicated or partial postings.
 *
 * <p><b>Work.</b> Tasks still open or FAILED, and how many claims were released and retried.
 */
final class Integrity {

    private Integrity() {
    }

    static Map<String, Object> check(Cluster cluster, long eventsAfter, int docReplicas) throws Exception {
        Http http = new Http(Duration.ofSeconds(2));
        JsonArray tasks = cluster.tasks();
        List<JsonObject> workers = cluster.workers();

        // Which documents each reachable node holds.
        Map<String, Set<String>> held = new HashMap<>();
        Set<String> unreachable = new HashSet<>();
        for (JsonObject worker : workers) {
            String id = worker.get("worker_id").getAsString();
            try {
                Http.Response response = http.get(worker.get("url").getAsString() + "/internal/docs", Duration.ofSeconds(20));
                Set<String> docs = new HashSet<>();
                for (JsonElement doc : response.json().getAsJsonArray("documents")) {
                    JsonObject d = doc.getAsJsonObject();
                    docs.add(d.get("book_id").getAsInt() + ":" + d.get("sha256").getAsString());
                }
                held.put(id, docs);
            } catch (Exception e) {
                unreachable.add(id);
            }
        }

        int acknowledgedDocs = 0;
        int fullyReplicated = 0;
        int underReplicated = 0;
        int temporarilyInaccessible = 0;
        int lost = 0;
        List<Integer> lostIds = new ArrayList<>();
        Map<String, Integer> open = new LinkedHashMap<>();
        List<JsonObject> indexed = new ArrayList<>();
        for (JsonElement element : tasks) {
            JsonObject task = element.getAsJsonObject();
            String state = task.get("state").getAsString();
            if (!state.equals("INGESTED") && !state.equals("INDEXED")) {
                open.merge(state, 1, Integer::sum);
                continue;
            }
            if (state.equals("INGESTED")) {
                open.merge(state, 1, Integer::sum);
            } else {
                indexed.add(task);
            }
            acknowledgedDocs++;
            String key = task.get("book_id").getAsInt() + ":" + task.get("sha256").getAsString();
            int copies = 0;
            boolean holderDown = false;
            for (String holder : task.get("holders").getAsString().split(",")) {
                if (held.getOrDefault(holder, Set.of()).contains(key)) {
                    copies++;
                } else if (unreachable.contains(holder)) {
                    holderDown = true;
                }
            }
            if (copies >= docReplicas) {
                fullyReplicated++;
            } else if (copies > 0) {
                underReplicated++;
            } else if (holderDown) {
                temporarilyInaccessible++;
            } else {
                lost++;
                lostIds.add(task.get("book_id").getAsInt());
            }
        }

        // Every acknowledged update must be searchable on every ready backend.
        Map<String, Object> perBackend = new LinkedHashMap<>();
        Set<Integer> missingAnywhere = new HashSet<>();
        for (JsonObject backend : cluster.searchPool()) {
            String url = backend.get("url").getAsString();
            int present = 0;
            int missing = 0;
            int wrongCount = 0;
            for (JsonObject task : indexed) {
                int bookId = task.get("book_id").getAsInt();
                Http.Response response = http.get(url + "/books/" + bookId, Duration.ofSeconds(10));
                if (response.status() == 200 && response.json() != null) {
                    if (response.json().get("word_count").getAsLong() == task.get("words").getAsLong()) {
                        present++;
                    } else {
                        wrongCount++;
                    }
                } else {
                    missing++;
                    missingAnywhere.add(bookId);
                }
            }
            perBackend.put(backend.get("worker_id").getAsString(), Map.of("present", present, "missing", missing,
                    "wrong_word_count", wrongCount));
        }

        Map<String, Integer> work = new LinkedHashMap<>();
        for (JsonElement element : cluster.events(eventsAfter)) {
            work.merge(element.getAsJsonObject().get("kind").getAsString(), 1, Integer::sum);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("checked_at_ms", System.currentTimeMillis());
        result.put("unreachable_nodes", unreachable);
        Map<String, Object> docs = new LinkedHashMap<>();
        docs.put("acknowledged", acknowledgedDocs);
        docs.put("with_all_" + docReplicas + "_copies", fullyReplicated);
        docs.put("under_replicated", underReplicated);
        docs.put("temporarily_inaccessible", temporarilyInaccessible);
        docs.put("lost", lost);
        docs.put("lost_ids", lostIds);
        result.put("documents", docs);
        Map<String, Object> index = new LinkedHashMap<>();
        index.put("acknowledged_updates", indexed.size());
        index.put("per_backend", perBackend);
        index.put("books_missing_somewhere", missingAnywhere.size());
        index.put("missing_ids", new ArrayList<>(missingAnywhere).subList(0, Math.min(100, missingAnywhere.size())));
        result.put("index", index);
        result.put("tasks_not_indexed", open);
        result.put("events_since_start", work);
        boolean noLoss = lost == 0 && missingAnywhere.isEmpty() && perBackend.values().stream()
                .allMatch(v -> ((Map<?, ?>) v).get("wrong_word_count").equals(0));
        result.put("no_data_loss_observed", noLoss);
        return result;
    }

    static void command(Config config) throws Exception {
        Cluster cluster = new Cluster(config);
        RunDir run = RunDir.create(config, "integrity", cluster.design());
        Map<String, Object> result = check(cluster, 0, config.getInt("DOC_REPLICAS", 2));
        run.json("integrity.json", result);
        System.out.println(RunDir.PRETTY.toJson(result));
    }

    /**
     * Design B after losing more members than backups: rebuild the index from the datalake. Lost
     * partitions can remove whole books (their metadata) or only some posting lists, which only the
     * query check reveals; in either case every acknowledged book is indexed again, which is idempotent.
     */
    static void recover(Config config) throws Exception {
        Cluster cluster = new Cluster(config);
        RunDir run = RunDir.create(config, "recover", cluster.design());
        Map<String, Object> before = check(cluster, 0, config.getInt("DOC_REPLICAS", 2));
        Map<String, Object> queriesBefore = Equivalence.check(cluster, Reference.forBooks(config, indexedIds(cluster)));
        before.put("query_results_equal_reference", queriesBefore.get("all_equal"));
        run.json("integrity_before.json", before);
        run.json("equivalence_before.json", queriesBefore);
        @SuppressWarnings("unchecked")
        List<Integer> missing = (List<Integer>) ((Map<String, Object>) before.get("index")).get("missing_ids");
        long start = System.currentTimeMillis();
        if (!missing.isEmpty() || !Boolean.TRUE.equals(queriesBefore.get("all_equal"))) {
            Http.Response response = cluster.http.postJson(cluster.coordinator + "/tasks/requeue-index", Map.of(),
                    Duration.ofSeconds(30), "X-Admin-Token", cluster.adminToken);
            System.out.println("Requeued every indexed book: " + response.text());
            cluster.waitPipeline(1_800_000);
            cluster.waitReplicasCaughtUp(300_000);
        } else {
            System.out.println("Nothing to recover: every book is present and every query matches the reference");
        }
        Map<String, Object> after = check(cluster, 0, config.getInt("DOC_REPLICAS", 2));
        Map<String, Object> queriesAfter = Equivalence.check(cluster, Reference.forBooks(config, indexedIds(cluster)));
        after.put("query_results_equal_reference", queriesAfter.get("all_equal"));
        after.put("recovery_seconds", (System.currentTimeMillis() - start) / 1000.0);
        run.json("integrity_after.json", after);
        run.json("equivalence_after.json", queriesAfter);
        System.out.println(RunDir.PRETTY.toJson(after));
        RunDir.index(config, List.of(run.id, "recover", cluster.design(), config.get("LABEL", ""), "", "",
                String.valueOf(start), run.dir.resolve("integrity_after.json").toString()));
    }

    static List<Integer> indexedIds(Cluster cluster) throws Exception {
        List<Integer> ids = new ArrayList<>();
        for (JsonElement t : cluster.tasks()) {
            if (t.getAsJsonObject().get("state").getAsString().equals("INDEXED")) {
                ids.add(t.getAsJsonObject().get("book_id").getAsInt());
            }
        }
        return ids;
    }
}
