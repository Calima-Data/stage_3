package com.calima.search.tools;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.BufferedWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Samples CPU, memory, network and data size of every node once a second, labelled with the phase
 * of the experiment, into {@code resources.csv}; the supporting processes (coordinator, gateway)
 * are sampled too, because their cost is part of each design.
 */
final class ResourceSampler implements AutoCloseable {

    record Row(long at, String phase, String node, String role, double processCpu, double hostCpu, long heapMb,
               long netRx, long netTx, long docsBytes, long indexBytes, long indexVersion, boolean inPool) {
        String csv() {
            return String.format(Locale.ROOT, "%d,%s,%s,%s,%.3f,%.3f,%d,%d,%d,%d,%d,%d,%s", at, phase, node, role, processCpu, hostCpu,
                    heapMb, netRx, netTx, docsBytes, indexBytes, indexVersion, inPool);
        }
    }

    static final String HEADER = "at_ms,phase,node,role,process_cpu,host_cpu,heap_used_mb,net_rx_bytes,net_tx_bytes,"
            + "docs_bytes,index_bytes,index_version,in_search_pool";

    private final Cluster cluster;
    private final BufferedWriter writer;
    private final AtomicReference<String> phase = new AtomicReference<>("setup");
    private final List<Row> rows = new ArrayList<>();
    private final Thread thread;
    private volatile boolean running = true;

    ResourceSampler(Cluster cluster, RunDir run) throws IOException {
        this.cluster = cluster;
        this.writer = run.csv("resources.csv", HEADER);
        this.thread = new Thread(this::loop, "resource-sampler");
        thread.setDaemon(true);
        thread.start();
    }

    void phase(String name) {
        phase.set(name);
    }

    private void loop() {
        while (running) {
            long now = System.currentTimeMillis();
            try {
                for (JsonObject worker : cluster.workers()) {
                    JsonElement health = worker.get("health");
                    if (health == null || !health.isJsonObject() || !worker.get("alive").getAsBoolean()) {
                        continue;
                    }
                    JsonObject h = health.getAsJsonObject();
                    JsonObject m = h.getAsJsonObject("metrics");
                    add(new Row(now, phase.get(), worker.get("worker_id").getAsString(), "worker",
                            dbl(m, "process_cpu"), dbl(m, "host_cpu"), lng(m, "heap_used_mb"), lng(m, "net_rx_bytes"),
                            lng(m, "net_tx_bytes"), lng(h.getAsJsonObject("documents"), "bytes"), indexBytes(h.getAsJsonObject("index")),
                            lng(h, "index_version"), worker.get("in_search_pool").getAsBoolean()));
                }
                JsonObject coordinator = cluster.get(cluster.coordinator + "/status").getAsJsonObject("metrics");
                add(new Row(now, phase.get(), "coordinator", "infrastructure", dbl(coordinator, "process_cpu"), dbl(coordinator, "host_cpu"),
                        lng(coordinator, "heap_used_mb"), lng(coordinator, "net_rx_bytes"), lng(coordinator, "net_tx_bytes"), 0, 0, 0, false));
                JsonObject gateway = cluster.get(cluster.gatewayAdmin + "/admin/stats").getAsJsonObject("metrics");
                add(new Row(now, phase.get(), "gateway", "infrastructure", dbl(gateway, "process_cpu"), dbl(gateway, "host_cpu"),
                        lng(gateway, "heap_used_mb"), lng(gateway, "net_rx_bytes"), lng(gateway, "net_tx_bytes"), 0, 0, 0, false));
            } catch (Exception e) {
                // A node that does not answer is simply missing from this sample.
            }
            try {
                Thread.sleep(Math.max(0, 1000 - (System.currentTimeMillis() - now)));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Bytes of index data on the node: the local SQLite copy (A), or owned plus backup entries (B). */
    static long indexBytes(JsonObject index) {
        if (index == null) {
            return 0;
        }
        if (index.has("index_bytes")) {
            return index.get("index_bytes").getAsLong();
        }
        long bytes = 0;
        for (String map : List.of("postings_map", "books_map")) {
            if (index.has(map)) {
                JsonObject stats = index.getAsJsonObject(map);
                bytes += stats.get("owned_bytes").getAsLong() + stats.get("backup_bytes").getAsLong();
            }
        }
        return bytes;
    }

    private synchronized void add(Row row) throws IOException {
        rows.add(row);
        writer.write(row.csv());
        writer.write('\n');
        writer.flush();
    }

    /** Per phase and node: mean CPU, peak heap, network bytes moved, and final data sizes. */
    synchronized List<Map<String, Object>> summary() {
        Map<String, List<Row>> groups = new LinkedHashMap<>();
        for (Row row : rows) {
            groups.computeIfAbsent(row.phase() + "|" + row.node(), k -> new ArrayList<>()).add(row);
        }
        List<Map<String, Object>> summary = new ArrayList<>();
        groups.forEach((key, list) -> {
            Row first = list.get(0);
            Row last = list.get(list.size() - 1);
            double seconds = Math.max(1, (last.at() - first.at()) / 1000.0);
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("phase", first.phase());
            s.put("node", first.node());
            s.put("role", first.role());
            s.put("samples", list.size());
            s.put("mean_process_cpu", Load.round(list.stream().mapToDouble(Row::processCpu).average().orElse(0)));
            s.put("mean_host_cpu", Load.round(list.stream().mapToDouble(Row::hostCpu).average().orElse(0)));
            s.put("max_heap_mb", list.stream().mapToLong(Row::heapMb).max().orElse(0));
            boolean net = first.netRx() >= 0 && last.netRx() >= 0;
            s.put("net_rx_mb_per_s", net ? Load.round((last.netRx() - first.netRx()) / seconds / 1e6) : null);
            s.put("net_tx_mb_per_s", net ? Load.round((last.netTx() - first.netTx()) / seconds / 1e6) : null);
            s.put("docs_mb", Load.round(last.docsBytes() / 1e6));
            s.put("index_mb", Load.round(last.indexBytes() / 1e6));
            summary.add(s);
        });
        return summary;
    }

    @Override
    public void close() throws IOException {
        running = false;
        thread.interrupt();
        writer.close();
    }

    private static double dbl(JsonObject o, String name) {
        return o != null && o.has(name) && !o.get(name).isJsonNull() ? o.get(name).getAsDouble() : -1;
    }

    private static long lng(JsonObject o, String name) {
        return o != null && o.has(name) && !o.get(name).isJsonNull() ? o.get(name).getAsLong() : -1;
    }
}
