package com.calima.search.tools;

import com.calima.search.common.Config;
import com.calima.search.common.Http;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The node-by-task matrix: proof that every worker can ingest, index and search.
 *
 * <p>For each worker in turn, the tool uses the deployed role mechanism to make it the only worker
 * with the ingest and index roles, submits one book, and records the task tokens of the ingestion
 * and the indexing it performed. Then it sends searches through the gateway with known request IDs
 * and records which worker served each. All roles are restored at the end. No code or restart is
 * involved: the same running processes take on different roles.
 */
final class Matrix {

    private Matrix() {
    }

    static void run(Config config) throws Exception {
        Cluster cluster = new Cluster(config);
        RunDir run = RunDir.create(config, "matrix", cluster.design());
        List<JsonObject> workers = cluster.aliveWorkers();
        Map<String, List<String>> original = new LinkedHashMap<>();
        for (JsonObject worker : workers) {
            List<String> roles = new ArrayList<>();
            worker.getAsJsonArray("roles").forEach(r -> roles.add(r.getAsString()));
            original.put(worker.get("worker_id").getAsString(), roles);
        }
        int base = Corpus.MARKER_BASE + 100_000 + (int) (System.currentTimeMillis() / 1000 % 800_000);
        List<Map<String, Object>> rows = new ArrayList<>();
        try {
            int k = 0;
            for (String workerId : original.keySet()) {
                for (String other : original.keySet()) {
                    cluster.setRoles(other, other.equals(workerId) ? List.of("ingest", "index", "search") : List.of("search"));
                }
                int book = base + k++;
                long submitted = System.currentTimeMillis();
                cluster.submit(List.of(book));
                JsonObject task = waitIndexed(cluster, book, 120_000);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("worker_id", workerId);
                row.put("book_id", book);
                row.put("ingested_by", task.get("ingest_worker").getAsString());
                row.put("ingest_task_token", task.get("ingest_token").getAsString());
                row.put("document_holders", task.get("holders").getAsString());
                row.put("indexed_by", task.get("index_worker").getAsString());
                row.put("index_task_token", task.get("index_token").getAsString());
                row.put("index_version", task.get("version").getAsLong());
                row.put("seconds", (System.currentTimeMillis() - submitted) / 1000.0);
                rows.add(row);
                System.out.printf("  %-22s ingested and indexed book %d (tokens %s / %s)%n", workerId, book,
                        row.get("ingest_task_token"), row.get("index_task_token"));
            }
        } finally {
            for (Map.Entry<String, List<String>> entry : original.entrySet()) {
                cluster.setRoles(entry.getKey(), entry.getValue());
            }
        }

        cluster.waitReplicasCaughtUp(120_000);
        Http http = new Http(Duration.ofSeconds(2));
        Map<String, String> firstRequestBy = new LinkedHashMap<>();
        List<Map<String, Object>> requests = new ArrayList<>();
        for (int i = 0; i < Math.max(12, workers.size() * 6); i++) {
            String requestId = run.id + "-q" + i;
            Http.Response response = http.get(cluster.gateway + "/search?q=" + URLEncoder.encode(Corpus.markerTerm(base), StandardCharsets.UTF_8),
                    Duration.ofSeconds(5), "X-Request-Id", requestId);
            String backend = response.header("X-Backend");
            requests.add(Map.of("request_id", requestId, "status", response.status(), "backend", String.valueOf(backend)));
            if (backend != null && response.status() == 200) {
                firstRequestBy.putIfAbsent(backend, requestId);
            }
        }

        JsonObject evidence = cluster.get(cluster.coordinator + "/evidence/matrix");
        StringBuilder md = new StringBuilder("# Node-by-task matrix, run " + run.id + "\n\n");
        md.append("Design ").append(cluster.design()).append(". Each row is one application worker; the coordinator and the gateway are ")
                .append("supporting infrastructure and do not appear. Task tokens identify the claims in the coordinator's event log ")
                .append("(`events.json`); request IDs appear in the gateway's `access.csv` and in the worker's counters.\n\n");
        md.append("| Worker | Host | Ingestion (book, task token) | Indexing (book, task token) | Search (request ID) |\n|---|---|---|---|---|\n");
        for (Map<String, Object> row : rows) {
            String workerId = (String) row.get("worker_id");
            String host = "";
            for (JsonElement w : evidence.getAsJsonArray("workers")) {
                if (w.getAsJsonObject().get("worker_id").getAsString().equals(workerId)) {
                    host = String.valueOf(w.getAsJsonObject().get("hostname")).replace("\"", "") + " / "
                            + String.valueOf(w.getAsJsonObject().get("host")).replace("\"", "");
                }
            }
            boolean ingestOk = workerId.equals(row.get("ingested_by"));
            boolean indexOk = workerId.equals(row.get("indexed_by"));
            md.append("| ").append(workerId).append(" | ").append(host)
                    .append(" | ").append(ingestOk ? "" : "NOT BY THIS WORKER: ").append(row.get("book_id")).append(", `").append(row.get("ingest_task_token")).append('`')
                    .append(" | ").append(indexOk ? "" : "NOT BY THIS WORKER: ").append(row.get("book_id")).append(", `").append(row.get("index_task_token")).append('`')
                    .append(" | ").append(firstRequestBy.containsKey(workerId) ? "`" + firstRequestBy.get(workerId) + "`" : "none served").append(" |\n");
        }
        run.json("matrix.json", Map.of("rows", rows, "requests", requests, "first_request_by_backend", firstRequestBy,
                "coordinator_evidence", evidence));
        run.json("events.json", cluster.events(0));
        run.text("matrix.md", md.toString());
        System.out.println(md);
        RunDir.index(config, List.of(run.id, "matrix", cluster.design(), config.get("LABEL", ""), "", String.valueOf(workers.size()),
                String.valueOf(System.currentTimeMillis()), run.dir.resolve("matrix.md").toString()));
    }

    static JsonObject waitIndexed(Cluster cluster, int book, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            JsonObject task = cluster.get(cluster.coordinator + "/tasks/" + book);
            String state = task.get("state").getAsString();
            if (state.equals("INDEXED")) {
                return task;
            }
            if (state.equals("FAILED")) {
                throw new IllegalStateException("Book " + book + " failed: " + task.get("last_error"));
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("Book " + book + " was not indexed within " + timeoutMs + " ms");
    }
}
